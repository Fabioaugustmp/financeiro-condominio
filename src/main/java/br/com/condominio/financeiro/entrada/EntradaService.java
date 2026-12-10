package br.com.condominio.financeiro.entrada;

import br.com.condominio.financeiro.armazenamento.ArmazenamentoArquivos;
import br.com.condominio.financeiro.armazenamento.ArquivoArmazenado;
import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.armazenamento.ArquivoInvalidoException;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.comum.RegistroNaoEncontradoException;
import br.com.condominio.financeiro.comum.lista.BuscaTexto;
import br.com.condominio.financeiro.comum.lista.ConsultaLista;
import br.com.condominio.financeiro.despesa.Comprovante;
import br.com.condominio.financeiro.despesa.ComprovanteRepository;
import br.com.condominio.financeiro.despesa.TipoComprovante;
import br.com.condominio.financeiro.espelho.EspelhoOutboxService;
import br.com.condominio.financeiro.espelho.OperacaoEspelho;
import br.com.condominio.financeiro.fechamento.FechamentoRepository;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtual;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Serviço de entradas financeiras (FIN-046). Separa receitas reais de adiantamentos da garantidora
 * ({@link OrigemEntrada#GARANTIDORA_ADIANTAMENTO}), que são dívida e não receita.
 */
@Service
public class EntradaService {

  private final EntradaRepository entradas;
  private final ContaRepository contas;
  private final ComprovanteRepository comprovantes;
  private final UsuarioRepository usuarios;
  private final ArmazenamentoArquivos armazenamento;
  private final UsuarioAtual usuarioAtual;
  private final VerificadorPerfil verificador;
  private final EspelhoOutboxService espelhoOutbox;
  private final FechamentoRepository fechamentos;

  public EntradaService(
      EntradaRepository entradas,
      ContaRepository contas,
      ComprovanteRepository comprovantes,
      UsuarioRepository usuarios,
      ArmazenamentoArquivos armazenamento,
      UsuarioAtual usuarioAtual,
      VerificadorPerfil verificador,
      EspelhoOutboxService espelhoOutbox,
      FechamentoRepository fechamentos) {
    this.entradas = entradas;
    this.contas = contas;
    this.comprovantes = comprovantes;
    this.usuarios = usuarios;
    this.armazenamento = armazenamento;
    this.usuarioAtual = usuarioAtual;
    this.verificador = verificador;
    this.espelhoOutbox = espelhoOutbox;
    this.fechamentos = fechamentos;
  }

  public static String formatarCodigo(long numero) {
    return String.format("E%04d", numero);
  }

  /**
   * Lista paginada no banco, com busca, filtros e ordenação, e os totais do resultado inteiro
   * calculados no banco: receitas, dívidas (adiantamento da garantidora) e geral (FIN-102).
   */
  @Transactional(readOnly = true)
  public ListaEntradas pesquisar(FiltroEntradas filtro, ConsultaLista consulta) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    Specification<Entrada> spec =
        (root, query, cb) -> {
          List<Predicate> predicados = new ArrayList<>();
          if (filtro.competencia() != null) {
            predicados.add(cb.equal(root.get("competencia"), filtro.competencia()));
          }
          if (filtro.contaId() != null) {
            predicados.add(cb.equal(root.get("conta").get("id"), filtro.contaId()));
          }
          if (filtro.origem() != null) {
            predicados.add(cb.equal(root.get("origem"), filtro.origem()));
          }
          Predicate busca =
              BuscaTexto.contem(
                  cb,
                  filtro.busca(),
                  root.<String>get("codigo"),
                  root.<String>get("pagante"),
                  root.<String>get("descricao"));
          if (busca != null) {
            predicados.add(busca);
          }
          return cb.and(predicados.toArray(new Predicate[0]));
        };
    Page<Entrada> pagina = consulta.executar(p -> entradas.findAll(spec, p));
    BigDecimal receitas = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    BigDecimal dividas = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    BigDecimal geral = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    for (Map.Entry<OrigemEntrada, BigDecimal> soma : entradas.somarPorOrigem(spec).entrySet()) {
      BigDecimal v = soma.getValue().setScale(2, RoundingMode.HALF_EVEN);
      geral = geral.add(v);
      if (soma.getKey().isDivida()) {
        dividas = dividas.add(v);
      } else if (soma.getKey() != OrigemEntrada.TRANSFERENCIA_INTERNA) {
        receitas = receitas.add(v);
      }
    }
    return new ListaEntradas(pagina, receitas, dividas, geral);
  }

  @Transactional(readOnly = true)
  public ResumoEntradas listar(LocalDate competenciaOpcional) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    List<Entrada> lista =
        competenciaOpcional == null
            ? entradas.findTodasDetalhadas()
            : entradas.findPorCompetenciaDetalhadas(competenciaOpcional.withDayOfMonth(1));
    return resumir(lista);
  }

  @Transactional(readOnly = true)
  public Entrada buscar(Long id) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    return entradas
        .findById(id)
        .orElseThrow(() -> new RegistroNaoEncontradoException("Entrada não encontrada."));
  }

  @Transactional(readOnly = true)
  public List<Comprovante> listarComprovantes(Long entradaId) {
    buscar(entradaId);
    return comprovantes.findByEntradaIdOrderByIdAsc(entradaId);
  }

  @Transactional(readOnly = true)
  public List<Conta> listarContas() {
    verificador.exigirAcao(Acao.VISUALIZAR);
    return contas.findAllByOrderByNomeAsc();
  }

  @Transactional
  public Entrada lancar(EntradaDados dados) {
    verificador.exigirAcao(Acao.LANCAR_ENTRADA);
    validarDados(dados);
    exigirMesAberto(dados.competencia(), "competencia");
    exigirMesAberto(dados.data(), "data");
    Conta conta = buscarConta(dados.contaId());
    String codigo = formatarCodigo(entradas.proximoNumeroCodigo());
    Entrada salva = entradas.save(Entrada.nova(codigo, conta, usuarioLancador(), dados));
    salvarComprovanteOpcional(salva, dados.comprovante());
    espelhoOutbox.enfileirarEntradaSeAplicavel(salva, OperacaoEspelho.CRIAR, List.of());
    return salva;
  }

  @Transactional
  public Entrada alterar(Long id, EntradaDados dados) {
    verificador.exigirAcao(Acao.LANCAR_ENTRADA);
    validarDados(dados);
    Entrada existente = buscar(id);
    exigirMesAberto(existente.getCompetencia(), "competencia");
    exigirMesAberto(existente.getData(), "data");
    exigirMesAberto(dados.competencia(), "competencia");
    exigirMesAberto(dados.data(), "data");
    Conta conta = buscarConta(dados.contaId());
    existente.alterar(conta, dados);
    salvarComprovanteOpcional(existente, dados.comprovante());
    espelhoOutbox.enfileirarEntradaSeAplicavel(
        existente, OperacaoEspelho.ATUALIZAR, linksComprovantesAtuais(existente.getId()));
    return existente;
  }

  /**
   * Estorna uma entrada de mês fechado criando entrada negativa no mês aberto (FIN-058/FIN-087).
   */
  @Transactional
  public Entrada estornar(
      Long entradaOriginalId, LocalDate dataEstorno, LocalDate competenciaAberta, String motivo) {
    verificador.exigirAcao(Acao.LANCAR_ENTRADA);
    if (motivo == null || motivo.isBlank()) {
      throw new CampoInvalidoException("motivo", "Informe o motivo do estorno.");
    }
    if (dataEstorno == null) {
      throw new CampoInvalidoException("data", "Informe a data do estorno.");
    }
    if (competenciaAberta == null) {
      throw new CampoInvalidoException("competencia", "Informe a competência aberta.");
    }
    exigirMesAberto(competenciaAberta, "competencia");
    exigirMesAberto(dataEstorno, "data");
    Entrada original = buscar(entradaOriginalId);
    if (original.isEstorno()) {
      throw new CampoInvalidoException("entradaId", "Não é possível estornar um estorno.");
    }
    if (!fechamentos.existsByMes(original.getCompetencia().withDayOfMonth(1))) {
      throw new CampoInvalidoException(
          "entradaId", "O mês desta entrada ainda está aberto; altere diretamente.");
    }
    String codigo = formatarCodigo(entradas.proximoNumeroCodigo());
    Entrada salva =
        entradas.save(
            Entrada.estorno(
                codigo, dataEstorno, competenciaAberta, usuarioLancador(), original, motivo));
    espelhoOutbox.enfileirarEntradaSeAplicavel(salva, OperacaoEspelho.CRIAR, List.of());
    return salva;
  }

  private void exigirMesAberto(LocalDate data, String campo) {
    if (data != null && fechamentos.existsByMes(data.withDayOfMonth(1))) {
      throw new CampoInvalidoException(
          campo, "Mês fechado não permite criar ou editar entradas (regra B09).");
    }
  }

  private List<String> linksComprovantesAtuais(Long entradaId) {
    List<String> links = new ArrayList<>();
    for (Comprovante c : comprovantes.findByEntradaIdOrderByIdAsc(entradaId)) {
      if (c.getUrlDriveEspelho() != null && !c.getUrlDriveEspelho().isBlank()) {
        links.add(c.getUrlDriveEspelho());
      } else if (c.getUrlExterna() != null && !c.getUrlExterna().isBlank()) {
        links.add(c.getUrlExterna());
      }
    }
    return links;
  }

  private void validarDados(EntradaDados dados) {
    if (dados.data() == null) {
      throw new CampoInvalidoException("data", "Informe a data da entrada.");
    }
    if (dados.contaId() == null) {
      throw new CampoInvalidoException("contaId", "Escolha a conta onde o valor entrou.");
    }
    if (dados.pagante() == null || dados.pagante().isBlank()) {
      throw new CampoInvalidoException("pagante", "Informe quem fez o pagamento.");
    }
    if (dados.formaRecebimento() == null) {
      throw new CampoInvalidoException("formaRecebimento", "Escolha a forma de recebimento.");
    }
    if (dados.origem() == null) {
      throw new CampoInvalidoException("origem", "Escolha a origem da entrada.");
    }
    if (dados.descricao() == null || dados.descricao().isBlank()) {
      throw new CampoInvalidoException("descricao", "Informe a descrição da entrada.");
    }
    if (dados.valor() == null || dados.valor().signum() <= 0) {
      throw new CampoInvalidoException("valor", "O valor da entrada precisa ser maior que zero.");
    }
    if (dados.competencia() == null) {
      throw new CampoInvalidoException("competencia", "Informe a competência.");
    }
  }

  private Conta buscarConta(Long contaId) {
    return contas
        .findById(contaId)
        .orElseThrow(() -> new CampoInvalidoException("contaId", "Conta não encontrada."));
  }

  private void salvarComprovanteOpcional(Entrada entrada, ArquivoEnviado arquivo) {
    if (arquivo == null || arquivo.conteudo() == null || arquivo.conteudo().length == 0) {
      return;
    }
    ArquivoArmazenado guardado;
    try {
      guardado = armazenamento.salvar(arquivo);
    } catch (ArquivoInvalidoException e) {
      throw new CampoInvalidoException("comprovante", e.getMessage());
    }
    comprovantes.save(
        Comprovante.deArquivoEntrada(entrada, TipoComprovante.COMPROVANTE_PAGAMENTO, guardado));
  }

  private static ResumoEntradas resumir(List<Entrada> lista) {
    BigDecimal receitas = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    BigDecimal dividas = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    BigDecimal geral = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    for (Entrada e : lista) {
      BigDecimal v = e.getValor();
      geral = geral.add(v);
      if (e.isDivida()) {
        dividas = dividas.add(v);
      } else if (e.getOrigem() != OrigemEntrada.TRANSFERENCIA_INTERNA) {
        receitas = receitas.add(v);
      }
    }
    return new ResumoEntradas(lista, receitas, dividas, geral);
  }

  private Usuario usuarioLancador() {
    Usuario atual = usuarioAtual.obter();
    if (atual.getId() != null) {
      return usuarios.getReferenceById(atual.getId());
    }
    return usuarios.findByEmail(atual.getEmail()).orElse(null);
  }
}
