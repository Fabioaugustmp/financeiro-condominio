package br.com.condominio.financeiro.cadastro.contrato;

import br.com.condominio.financeiro.armazenamento.ArmazenamentoArquivos;
import br.com.condominio.financeiro.armazenamento.ArquivoArmazenado;
import br.com.condominio.financeiro.armazenamento.ArquivoInvalidoException;
import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorRepository;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.comum.Formatadores;
import br.com.condominio.financeiro.comum.RegistroNaoEncontradoException;
import br.com.condominio.financeiro.comum.lista.BuscaTexto;
import br.com.condominio.financeiro.comum.lista.ConsultaLista;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cadastro de contratos. Leitura para todos; edição só para o FINANCEIRO. */
@Service
public class ContratoService {

  private static final String PDF = "application/pdf";
  private static final List<StatusDespesa> STATUS_PAGOS =
      List.of(StatusDespesa.PAGA, StatusDespesa.CONCILIADA, StatusDespesa.MIGRADA);

  private final ContratoRepository contratos;
  private final FornecedorRepository fornecedores;
  private final CategoriaRepository categorias;
  private final DespesaRepository despesas;
  private final ArmazenamentoArquivos armazenamento;
  private final VerificadorPerfil verificador;
  private final Formatadores fmt;

  public ContratoService(
      ContratoRepository contratos,
      FornecedorRepository fornecedores,
      CategoriaRepository categorias,
      DespesaRepository despesas,
      ArmazenamentoArquivos armazenamento,
      VerificadorPerfil verificador,
      Formatadores fmt) {
    this.contratos = contratos;
    this.fornecedores = fornecedores;
    this.categorias = categorias;
    this.despesas = despesas;
    this.armazenamento = armazenamento;
    this.verificador = verificador;
    this.fmt = fmt;
  }

  @Transactional(readOnly = true)
  public Page<Contrato> pesquisar(FiltroContratos filtro, ConsultaLista consulta) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    Specification<Contrato> spec =
        (root, query, cb) -> {
          List<Predicate> predicados = new ArrayList<>();
          if (filtro.situacao() != null) {
            predicados.add(cb.equal(root.get("situacao"), filtro.situacao()));
          }
          Predicate busca =
              BuscaTexto.contem(
                  cb,
                  filtro.busca(),
                  root.<String>get("objeto"),
                  root.get("fornecedor").<String>get("nome"));
          if (busca != null) {
            predicados.add(busca);
          }
          return cb.and(predicados.toArray(new Predicate[0]));
        };
    return consulta.executar(p -> contratos.findAll(spec, p));
  }

  @Transactional(readOnly = true)
  public List<Contrato> listar() {
    verificador.exigirAcao(Acao.VISUALIZAR);
    return contratos.findAllByOrderByObjetoAsc();
  }

  @Transactional(readOnly = true)
  public Contrato buscar(Long id) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    return contratos
        .findById(id)
        .orElseThrow(() -> new RegistroNaoEncontradoException("Contrato não encontrado."));
  }

  /**
   * Ficha completa do contrato com despesas ligadas, parcelas pagas, próxima parcela e reajuste.
   */
  @Transactional(readOnly = true)
  public FichaContrato ficha(Long id) {
    Contrato contrato = buscar(id);
    List<Despesa> ligadas = despesas.findByContratoIdOrderByCompetenciaDescIdDesc(id);
    Integer parcelasPagas = null;
    Integer proximaParcela = null;
    if (contrato.getParcelasTotais() != null) {
      Integer maior = despesas.findMaiorParcelaPaga(id, STATUS_PAGOS);
      parcelasPagas = maior == null ? 0 : maior;
      proximaParcela = parcelasPagas < contrato.getParcelasTotais() ? parcelasPagas + 1 : null;
    }
    String ultimoReajuste = calcularUltimoReajuste(ligadas, contrato);
    return new FichaContrato(contrato, ligadas, parcelasPagas, proximaParcela, ultimoReajuste);
  }

  private String calcularUltimoReajuste(List<Despesa> ligadasDesc, Contrato contrato) {
    if (contrato.isPagamentoEmPartes()) {
      return null;
    }
    List<Despesa> cronologica = new ArrayList<>();
    for (Despesa d : ligadasDesc) {
      if (STATUS_PAGOS.contains(d.getStatus())) {
        cronologica.add(d);
      }
    }
    Collections.reverse(cronologica);
    String ultimo = null;
    BigDecimal anterior = null;
    for (Despesa d : cronologica) {
      BigDecimal atual = d.getValorTotal();
      if (anterior != null && atual.compareTo(anterior) > 0) {
        ultimo =
            fmt.competencia(d.getCompetencia())
                + ": "
                + fmt.dinheiro(anterior)
                + " → "
                + fmt.dinheiro(atual);
      }
      anterior = atual;
    }
    return ultimo;
  }

  @Transactional
  public Contrato criar(ContratoDados dados) {
    verificador.exigirAcao(Acao.EDITAR_CADASTROS);
    Fornecedor fornecedor = fornecedor(dados);
    Categoria categoria = categoria(dados);
    validarRegras(dados);
    if (dados.pdf() == null
        || dados.pdf().conteudo() == null
        || dados.pdf().conteudo().length == 0) {
      throw new CampoInvalidoException("arquivo", "Anexe o PDF do contrato.");
    }
    Contrato contrato = Contrato.novo(dados, fornecedor, categoria);
    anexar(contrato, dados);
    return contratos.save(contrato);
  }

  @Transactional
  public Contrato alterar(Long id, ContratoDados dados) {
    verificador.exigirAcao(Acao.EDITAR_CADASTROS);
    Contrato contrato = buscar(id);
    Fornecedor fornecedor = fornecedor(dados);
    Categoria categoria = categoria(dados);
    validarRegras(dados);
    contrato.alterar(dados, fornecedor, categoria);
    anexar(contrato, dados);
    return contrato;
  }

  private void anexar(Contrato contrato, ContratoDados dados) {
    if (dados.pdf() == null
        || dados.pdf().conteudo() == null
        || dados.pdf().conteudo().length == 0) {
      return;
    }
    ArquivoArmazenado guardado;
    try {
      guardado = armazenamento.salvar(dados.pdf());
    } catch (ArquivoInvalidoException e) {
      throw new CampoInvalidoException("arquivo", e.getMessage());
    }
    if (!PDF.equals(guardado.tipo())) {
      throw new CampoInvalidoException("arquivo", "O contrato precisa ser um arquivo PDF.");
    }
    contrato.anexarPdf(guardado.chave(), guardado.nomeOriginal());
  }

  private void validarRegras(ContratoDados dados) {
    if (dados.fim() != null && dados.inicio() != null && dados.fim().isBefore(dados.inicio())) {
      throw new CampoInvalidoException("fim", "A data final não pode ser antes da data inicial.");
    }
    if (dados.parcelasTotais() != null && dados.parcelasTotais() < 1) {
      throw new CampoInvalidoException(
          "parcelasTotais", "O total de parcelas deve ser pelo menos 1.");
    }
  }

  private Fornecedor fornecedor(ContratoDados dados) {
    return fornecedores
        .findById(dados.fornecedorId())
        .orElseThrow(() -> new CampoInvalidoException("fornecedorId", "Escolha um fornecedor."));
  }

  private Categoria categoria(ContratoDados dados) {
    return categorias
        .findById(dados.categoriaId())
        .orElseThrow(() -> new CampoInvalidoException("categoriaId", "Escolha uma categoria."));
  }
}
