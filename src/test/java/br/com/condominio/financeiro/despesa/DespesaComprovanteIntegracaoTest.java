package br.com.condominio.financeiro.despesa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaDados;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.cadastro.conta.TipoConta;
import br.com.condominio.financeiro.cadastro.contrato.Contrato;
import br.com.condominio.financeiro.cadastro.contrato.ContratoDados;
import br.com.condominio.financeiro.cadastro.contrato.ContratoRepository;
import br.com.condominio.financeiro.cadastro.contrato.SituacaoContrato;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorDados;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.SituacaoFornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.TipoFornecedor;
import br.com.condominio.financeiro.comum.AcessoNegadoException;
import br.com.condominio.financeiro.despesa.regras.ValidacaoDespesaException;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes de integração da FIN-023: gravação/leitura completa de Despesa e Comprovante e validação
 * das restrições CHECK e UNIQUE diretamente no PostgreSQL.
 */
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class DespesaComprovanteIntegracaoTest extends IntegracaoTest {

  @Autowired DespesaService servico;
  @Autowired DespesaRepository despesas;
  @Autowired ComprovanteRepository comprovantes;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired ContratoRepository contratos;
  @Autowired ContaRepository contas;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired JdbcTemplate jdbc;

  @PersistenceContext EntityManager em;

  private Usuario lancador;
  private Fornecedor fornecedor;
  private Categoria categoria;
  private Contrato contrato;
  private Conta conta;

  @BeforeEach
  void prepararBase() {
    lancador =
        usuarios.save(Usuario.novo("lanc-desp@condominio.com", "Lançador Desp", Perfil.LANCADOR));
    usuarioAtual.definir(lancador);

    categoria =
        categorias.save(
            Categoria.nova("Manutenção Elevadores FIN023", GrupoCategoria.MANUTENCAO, true));
    fornecedor =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Elevadores FIN023 LTDA",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    categoria.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                categoria,
                SituacaoFornecedor.ATIVO));
    contrato =
        contratos.save(
            Contrato.novo(
                new ContratoDados(
                    fornecedor.getId(),
                    categoria.getId(),
                    "Manutenção mensal FIN023",
                    new BigDecimal("2136.26"),
                    36,
                    LocalDate.of(2025, 1, 1),
                    null,
                    "IPCA",
                    null,
                    false,
                    SituacaoContrato.VIGENTE,
                    null),
                fornecedor,
                categoria));
    conta =
        contas.save(
            Conta.nova(
                new ContaDados(
                    "Sicoob FIN023",
                    "Sicoob",
                    null,
                    null,
                    TipoConta.CORRENTE,
                    BigDecimal.ZERO,
                    LocalDate.of(2025, 11, 1))));
    em.flush();
  }

  private DespesaDados dadosCompletos(String nfNumero, int parcela, int totalParcelas) {
    ArquivoEnviado pdf =
        new ArquivoEnviado(
            "nf-100.pdf", "%PDF-1.7 nota fiscal".getBytes(StandardCharsets.US_ASCII));
    return new DespesaDados(
        fornecedor.getId(),
        categoria.getId(),
        contrato.getId(),
        "Manutenção preventiva elevadores",
        LocalDate.of(2026, 10, 15),
        nfNumero,
        LocalDate.of(2026, 10, 10),
        parcela,
        totalParcelas,
        LocalDate.of(2026, 10, 25),
        null,
        FormaPagamento.BOLETO,
        conta.getId(),
        OrigemRecurso.PREVISAO_ORCAMENTARIA,
        new BigDecimal("2000.00"),
        new BigDecimal("100.50"),
        new BigDecimal("35.76"),
        TipoGasto.FIXO,
        "Dentro do contrato",
        List.of(
            AnexoComprovante.deArquivo(TipoComprovante.NF, pdf),
            AnexoComprovante.deUrlExterna(
                TipoComprovante.BOLETO, "https://drive.google.com/open?id=abc123")));
  }

  @Test
  void gravaELeDespesaCompletaComCodigoSequencialTotalCalculadoEComprovantes() {
    Despesa primeira = servico.lancar(dadosCompletos("NF-001", 1, 36));
    Despesa segunda = servico.lancar(dadosCompletos("NF-002", 2, 36));
    em.flush();
    em.clear();

    Despesa lida = servico.buscar(primeira.getId());
    List<Comprovante> anexos = servico.listarComprovantes(primeira.getId());

    assertThat(lida.getCodigo()).matches("D\\d{4,}");
    assertThat(segunda.getCodigo()).isNotEqualTo(primeira.getCodigo());
    assertThat(lida.getDataLancamento()).isEqualTo(LocalDate.of(2026, 11, 16));
    assertThat(lida.getLancadoPor().getEmail()).isEqualTo("lanc-desp@condominio.com");
    assertThat(lida.getFornecedor().getId()).isEqualTo(fornecedor.getId());
    assertThat(lida.getCategoria().getId()).isEqualTo(categoria.getId());
    assertThat(lida.getContrato().getId()).isEqualTo(contrato.getId());
    assertThat(lida.getConta().getId()).isEqualTo(conta.getId());
    assertThat(lida.getCompetencia()).isEqualTo(LocalDate.of(2026, 10, 1));
    assertThat(lida.getValorLiquido()).isEqualByComparingTo("2000.00");
    assertThat(lida.getIssRetido()).isEqualByComparingTo("100.50");
    assertThat(lida.getFederalRetido()).isEqualByComparingTo("35.76");
    assertThat(lida.getValorTotal()).isEqualByComparingTo("2136.26");
    assertThat(lida.getStatus()).isEqualTo(StatusDespesa.LANCADA);

    assertThat(anexos).hasSize(2);
    Comprovante arquivo = anexos.get(0);
    assertThat(arquivo.getTipo()).isEqualTo(TipoComprovante.NF);
    assertThat(arquivo.getArquivoChave()).endsWith(".pdf");
    assertThat(arquivo.getArquivoNome()).isEqualTo("nf-100.pdf");
    assertThat(arquivo.getArquivoTipo()).isEqualTo("application/pdf");
    assertThat(arquivo.getSha256()).hasSize(64);

    Comprovante link = anexos.get(1);
    assertThat(link.getTipo()).isEqualTo(TipoComprovante.BOLETO);
    assertThat(link.getUrlExterna()).isEqualTo("https://drive.google.com/open?id=abc123");
    assertThat(link.getArquivoChave()).isNull();
  }

  @Test
  void apenasLancadorPodeLancarDespesa() {
    usuarioAtual.definir(Usuario.novo("fin-desp@condominio.com", "Financeiro", Perfil.FINANCEIRO));

    assertThatThrownBy(() -> servico.lancar(dadosCompletos("NF-PERM", 1, 1)))
        .isInstanceOf(AcessoNegadoException.class);
  }

  @Test
  void checkDoBancoBloqueiaValorLiquidoZeradoOuNegativoSemEstorno() {
    DespesaDados zerada =
        new DespesaDados(
            fornecedor.getId(),
            categoria.getId(),
            null,
            "Valor zerado",
            LocalDate.of(2026, 10, 1),
            null,
            null,
            1,
            1,
            null,
            null,
            FormaPagamento.PIX,
            null,
            OrigemRecurso.SALDO_EM_CONTA,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            TipoGasto.EVENTUAL,
            null,
            List.of());

    // Regra B01 bloqueia no serviço antes do banco.
    assertThatThrownBy(() -> servico.lancar(zerada))
        .isInstanceOfSatisfying(
            ValidacaoDespesaException.class,
            ex -> assertThat(ex.mensagensPorCampo()).containsKey("valorLiquido"));

    // E o CHECK do banco continua protegendo mesmo fora do serviço.
    assertThatThrownBy(
            () -> {
              despesas.save(
                  Despesa.nova(
                      "D99990",
                      LocalDate.of(2026, 11, 16),
                      lancador,
                      fornecedor,
                      categoria,
                      null,
                      null,
                      zerada,
                      BigDecimal.ZERO,
                      StatusDespesa.LANCADA));
              despesas.flush();
            })
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void checkDoBancoBloqueiaParcelaForaDoIntervalo() {
    DespesaDados parcelaErrada = dadosCompletos("NF-PARC", 4, 3);

    // Regra B05 bloqueia no serviço antes do banco.
    assertThatThrownBy(() -> servico.lancar(parcelaErrada))
        .isInstanceOfSatisfying(
            ValidacaoDespesaException.class,
            ex -> assertThat(ex.mensagensPorCampo()).containsKey("parcela"));

    // E o CHECK do banco continua protegendo mesmo fora do serviço.
    assertThatThrownBy(
            () -> {
              despesas.save(
                  Despesa.nova(
                      "D99992",
                      LocalDate.of(2026, 11, 16),
                      lancador,
                      fornecedor,
                      categoria,
                      contrato,
                      conta,
                      parcelaErrada,
                      new BigDecimal("2136.26"),
                      StatusDespesa.LANCADA));
              despesas.flush();
            })
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void checkDoBancoBloqueiaCompetenciaForaDoDiaUm() {
    assertThatThrownBy(() ->
            jdbc.update(
                """
                INSERT INTO despesa (
                  id, codigo, data_lancamento, fornecedor_id, categoria_id, descricao,
                  competencia, parcela, total_parcelas, forma_pagamento, origem_recurso,
                  valor_liquido, iss_retido, federal_retido, valor_total, tipo_gasto,
                  status, transferencia_migrada, criado_em
                ) VALUES (
                  nextval('despesa_seq'), 'D99991', '2026-11-16', ?, ?, 'Dia errado',
                  '2026-10-15', 1, 1, 'PIX', 'SALDO_EM_CONTA',
                  100.00, 0, 0, 100.00, 'EVENTUAL', 'LANCADA', false, now()
                )
                """,
                fornecedor.getId(),
                categoria.getId()))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void checkDoBancoBloqueiaComprovanteSemArquivoNemUrlExterna() {
    Despesa d = servico.lancar(dadosCompletos("NF-COMP", 1, 36));
    em.flush();

    assertThatThrownBy(() ->
            jdbc.update(
                """
                INSERT INTO comprovante (id, despesa_id, tipo, criado_em)
                VALUES (nextval('comprovante_seq'), ?, 'NF', now())
                """,
                d.getId()))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void uniqueB04NoBancoBloqueiaDuplicidadeAtivaMasPermiteQuandoCanceladaOuMigrada() {
    DespesaDados duplicada = dadosCompletos("NF-DUP-01", 1, 36);
    servico.lancar(duplicada);
    em.flush();

    // Regra B04 bloqueia no serviço antes de chegar ao banco.
    assertThatThrownBy(() -> servico.lancar(duplicada))
        .isInstanceOfSatisfying(
            ValidacaoDespesaException.class,
            ex -> assertThat(ex.mensagensPorCampo()).containsKey("nfNumero"));

    // E o índice UNIQUE parcial do PostgreSQL continua protegendo mesmo fora do serviço.
    assertThatThrownBy(
            () -> {
              despesas.save(
                  Despesa.nova(
                      "D99993",
                      LocalDate.of(2026, 11, 16),
                      lancador,
                      fornecedor,
                      categoria,
                      contrato,
                      conta,
                      duplicada,
                      new BigDecimal("2136.26"),
                      StatusDespesa.LANCADA));
              despesas.flush();
            })
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void uniqueB04PermiteReenviarDepoisDeCancelarEPermiteMigradasDuplicadas() {
    Despesa primeira = servico.lancar(dadosCompletos("NF-CANC-01", 1, 36));
    primeira.cancelar("Lançada com erro");
    em.flush();

    Despesa segunda = servico.lancar(dadosCompletos("NF-CANC-01", 1, 36));
    em.flush();
    assertThat(segunda.getId()).isNotNull();

    // Sem NF (null) também não viola o índice único parcial.
    Despesa semNf1 = servico.lancar(dadosCompletos(null, 2, 36));
    Despesa semNf2 = servico.lancar(dadosCompletos(null, 3, 36));
    em.flush();
    assertThat(semNf1.getId()).isNotEqualTo(semNf2.getId());

    // Duas despesas MIGRADA com a mesma chave (como na planilha histórica) são aceitas pelo banco.
    DespesaDados dadosMigrada = dadosCompletos("NF-MIG-DUP", 1, 36);
    BigDecimal total =
        DespesaService.calcularValorTotal(
            dadosMigrada.valorLiquido(), dadosMigrada.issRetido(), dadosMigrada.federalRetido());
    despesas.save(
        Despesa.migrada(
            "D80001",
            LocalDate.of(2025, 11, 6),
            fornecedor,
            categoria,
            null,
            null,
            dadosMigrada,
            total,
            "04/11/2025",
            "Achado teste",
            new BigDecimal("2136.26"),
            false));
    despesas.save(
        Despesa.migrada(
            "D80002",
            LocalDate.of(2025, 11, 6),
            fornecedor,
            categoria,
            null,
            null,
            dadosMigrada,
            total,
            "04/11/2025",
            "Achado teste",
            new BigDecimal("2136.26"),
            false));
    em.flush();

    assertThat(despesas.findByCodigo("D80001")).isPresent();
    assertThat(despesas.findByCodigo("D80002")).isPresent();
  }
}
