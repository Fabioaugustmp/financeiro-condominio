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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Serviço de transferências internas entre contas do condomínio (FIN-047). Registra aplicações e
 * resgates do fundo de reserva e repasses internos, preservando contas e tarifa separadamente.
 */
@Service
public class TransferenciaInternaService {

  private final TransferenciaInternaRepository transferencias;
  private final ContaRepository contas;
  private final ComprovanteRepository comprovantes;
  private final UsuarioRepository usuarios;
  private final ArmazenamentoArquivos armazenamento;
  private final UsuarioAtual usuarioAtual;
  private final VerificadorPerfil verificador;
  private final EspelhoOutboxService espelhoOutbox;
  private final FechamentoRepository fechamentos;

  public TransferenciaInternaService(
      TransferenciaInternaRepository transferencias,
      ContaRepository contas,
      ComprovanteRepository comprovantes,
      UsuarioRepository usuarios,
      ArmazenamentoArquivos armazenamento,
      UsuarioAtual usuarioAtual,
      VerificadorPerfil verificador,
      EspelhoOutboxService espelhoOutbox,
      FechamentoRepository fechamentos) {
    this.transferencias = transferencias;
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
    return String.format("T%04d", numero);
  }

  /** Lista paginada no banco com busca, filtros e ordenação (FIN-102). */
  @Transactional(readOnly = true)
  public Page<TransferenciaInterna> pesquisar(FiltroTransferencias filtro, ConsultaLista consulta) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    Specification<TransferenciaInterna> spec =
        (root, query, cb) -> {
          List<Predicate> predicados = new ArrayList<>();
          if (filtro.competencia() != null) {
            predicados.add(cb.equal(root.get("competencia"), filtro.competencia()));
          }
          if (filtro.contaId() != null) {
            predicados.add(
                cb.or(
                    cb.equal(root.get("contaOrigem").get("id"), filtro.contaId()),
                    cb.equal(root.get("contaDestino").get("id"), filtro.contaId())));
          }
          Predicate busca =
              BuscaTexto.contem(
                  cb, filtro.busca(), root.<String>get("codigo"), root.<String>get("motivo"));
          if (busca != null) {
            predicados.add(busca);
          }
          return cb.and(predicados.toArray(new Predicate[0]));
        };
    return consulta.executar(p -> transferencias.findAll(spec, p));
  }

  @Transactional(readOnly = true)
  public List<TransferenciaInterna> listar(LocalDate competenciaOpcional) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    return competenciaOpcional == null
        ? transferencias.findTodasDetalhadas()
        : transferencias.findPorCompetenciaDetalhadas(competenciaOpcional.withDayOfMonth(1));
  }

  @Transactional(readOnly = true)
  public TransferenciaInterna buscar(Long id) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    return transferencias
        .findById(id)
        .orElseThrow(() -> new RegistroNaoEncontradoException("Transferência não encontrada."));
  }

  @Transactional(readOnly = true)
  public List<Comprovante> listarComprovantes(Long transferenciaId) {
    buscar(transferenciaId);
    return comprovantes.findByTransferenciaIdOrderByIdAsc(transferenciaId);
  }

  @Transactional(readOnly = true)
  public List<Conta> listarContas() {
    verificador.exigirAcao(Acao.VISUALIZAR);
    return contas.findAllByOrderByNomeAsc();
  }

  @Transactional
  public TransferenciaInterna registrar(TransferenciaDados dados) {
    verificador.exigirAcao(Acao.LANCAR_ENTRADA);
    validarDados(dados);
    if (fechamentos.existsByMes(dados.competencia().withDayOfMonth(1))
        || fechamentos.existsByMes(dados.data().withDayOfMonth(1))) {
      throw new CampoInvalidoException(
          "competencia", "Mês fechado não permite registrar transferências (regra B09).");
    }
    Conta origem = buscarConta(dados.contaOrigemId(), "contaOrigemId");
    Conta destino = buscarConta(dados.contaDestinoId(), "contaDestinoId");
    String codigo = formatarCodigo(transferencias.proximoNumeroCodigo());
    TransferenciaInterna salva =
        transferencias.save(
            TransferenciaInterna.nova(codigo, origem, destino, usuarioLancador(), dados, null));
    salvarComprovanteOpcional(salva, dados.comprovante());
    espelhoOutbox.enfileirarTransferenciaFundoSeAplicavel(salva, OperacaoEspelho.CRIAR, List.of());
    return salva;
  }

  private void validarDados(TransferenciaDados dados) {
    if (dados.data() == null) {
      throw new CampoInvalidoException("data", "Informe a data da transferência.");
    }
    if (dados.competencia() == null) {
      throw new CampoInvalidoException("competencia", "Informe a competência.");
    }
    if (dados.contaOrigemId() == null) {
      throw new CampoInvalidoException("contaOrigemId", "Escolha a conta de origem.");
    }
    if (dados.contaDestinoId() == null) {
      throw new CampoInvalidoException("contaDestinoId", "Escolha a conta de destino.");
    }
    if (dados.contaOrigemId().equals(dados.contaDestinoId())) {
      throw new CampoInvalidoException(
          "contaDestinoId", "A conta de destino precisa ser diferente da conta de origem.");
    }
    if (dados.valor() == null || dados.valor().signum() <= 0) {
      throw new CampoInvalidoException(
          "valor", "O valor da transferência precisa ser maior que zero.");
    }
    if (dados.tarifa() != null && dados.tarifa().signum() < 0) {
      throw new CampoInvalidoException("tarifa", "A tarifa não pode ser negativa.");
    }
    if (dados.motivo() == null || dados.motivo().isBlank()) {
      throw new CampoInvalidoException("motivo", "Informe o motivo da transferência.");
    }
  }

  private Conta buscarConta(Long id, String campo) {
    return contas
        .findById(id)
        .orElseThrow(() -> new CampoInvalidoException(campo, "Conta não encontrada."));
  }

  private void salvarComprovanteOpcional(
      TransferenciaInterna transferencia, ArquivoEnviado arquivo) {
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
        Comprovante.deArquivoTransferencia(
            transferencia, TipoComprovante.COMPROVANTE_PAGAMENTO, guardado));
  }

  private Usuario usuarioLancador() {
    Usuario atual = usuarioAtual.obter();
    if (atual.getId() != null) {
      return usuarios.getReferenceById(atual.getId());
    }
    return usuarios.findByEmail(atual.getEmail()).orElse(null);
  }
}
