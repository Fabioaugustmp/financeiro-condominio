package br.com.condominio.financeiro.fechamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.aprovacao.AprovacaoService;
import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.cadastro.alcada.Alcada;
import br.com.condominio.financeiro.cadastro.alcada.AlcadaRepository;
import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaDados;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.cadastro.conta.TipoConta;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorDados;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.SituacaoFornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.TipoFornecedor;
import br.com.condominio.financeiro.comum.AcessoNegadoException;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.despesa.AnexoComprovante;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaDados;
import br.com.condominio.financeiro.despesa.DespesaService;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.TipoComprovante;
import br.com.condominio.financeiro.despesa.TipoGasto;
import br.com.condominio.financeiro.entrada.EntradaDados;
import br.com.condominio.financeiro.entrada.EntradaService;
import br.com.condominio.financeiro.entrada.FormaRecebimento;
import br.com.condominio.financeiro.entrada.OrigemEntrada;
import br.com.condominio.financeiro.extrato.ConciliacaoService;
import br.com.condominio.financeiro.extrato.ImportacaoExtratoService;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes da FIN-056: não fecha com pré-condição vermelha; só FINANCEIRO fecha; só REVISOR assina;
 * grava saldos por conta; somente mês assinado fica disponível ao painel público.
 */
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class FechamentoServiceTest extends IntegracaoTest {

  private static final byte[] PDF = "%PDF-1.4\n% fin056\n".getBytes(StandardCharsets.US_ASCII);
  private static final YearMonth OUTUBRO_2026 = YearMonth.of(2026, 10);

  @Autowired FechamentoService fechamentoService;
  @Autowired ImportacaoExtratoService importacaoService;
  @Autowired ConciliacaoService conciliacaoService;
  @Autowired DespesaService despesaService;
  @Autowired AprovacaoService aprovacaoService;
  @Autowired EntradaService entradaService;
  @Autowired AlcadaRepository alcadas;
  @Autowired ContaRepository contas;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired JdbcTemplate jdbc;

  private Usuario lancador;
  private Usuario financeiro;
  private Usuario sindico;
  private Usuario revisor;
  private Conta conta;
  private Categoria categoria;
  private Fornecedor fornecedor;

  @BeforeEach
  void preparar() {
    jdbc.execute("DELETE FROM fechamento");
    jdbc.execute("DELETE FROM alerta");
    jdbc.execute("DELETE FROM lancamento_extrato");
    jdbc.execute("DELETE FROM importacao_extrato");
    jdbc.execute("DELETE FROM comprovante");
    jdbc.execute("DELETE FROM transferencia_interna");
    jdbc.execute("DELETE FROM entrada");
    jdbc.execute("DELETE FROM despesa");
    jdbc.execute("DELETE FROM conta");
    jdbc.execute("DELETE FROM alcada");

    alcadas.save(
        Alcada.nova(
            new BigDecimal("2000.00"),
            new BigDecimal("20000.00"),
            LocalDate.of(2025, 1, 1),
            null,
            null));
    lancador = usuarios.save(Usuario.novo("lanc-056@condominio.com", "Lançador", Perfil.LANCADOR));
    financeiro =
        usuarios.save(Usuario.novo("fin-056@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    sindico = usuarios.save(Usuario.novo("sind-056@condominio.com", "Síndico", Perfil.SINDICO));
    revisor = usuarios.save(Usuario.novo("rev-056@condominio.com", "Revisor", Perfil.REVISOR));
    conta =
        contas.save(
            Conta.nova(
                new ContaDados(
                    "Sicoob FIN056",
                    "Sicoob",
                    "4340",
                    "56001-1",
                    TipoConta.CORRENTE,
                    new BigDecimal("5000.00"),
                    LocalDate.of(2025, 1, 1))));
    categoria = categorias.save(Categoria.nova("Água FIN056", GrupoCategoria.ORDINARIA, false));
    fornecedor =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Saneago FIN056",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    categoria.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                categoria,
                SituacaoFornecedor.ATIVO));
  }

  @Test
  void fluxoCompletoDeFechamentoAssinaturaERestricoesDePerfilEChecklist() {
    // 1) Não fecha com pré-condição vermelha (sem extrato importado).
    usuarioAtual.definir(financeiro);
    assertThatThrownBy(() -> fechamentoService.fechar(OUTUBRO_2026, null))
        .isInstanceOf(CampoInvalidoException.class)
        .hasMessageContaining("pré-condições pendentes");

    // Prepara mês 100% verde: 5000 + 2000 - 500 = 6500.00.
    criarDespesaPaga("NF-56-1", new BigDecimal("500.00"), LocalDate.of(2026, 10, 10));
    usuarioAtual.definir(lancador);
    entradaService.lancar(
        new EntradaDados(
            LocalDate.of(2026, 10, 5),
            conta.getId(),
            "Assiscon",
            FormaRecebimento.PIX,
            OrigemEntrada.GARANTIDORA_REPASSE,
            "Repasse",
            new BigDecimal("2000.00"),
            LocalDate.of(2026, 10, 1),
            null));
    usuarioAtual.definir(financeiro);
    String ofx =
        """
        OFXHEADER:100
        DATA:OFXSGML
        CHARSET:1252
        <OFX>
        <BANKMSGSRSV1><STMTTRNRS><STMTRS>
        <BANKACCTFROM><ACCTID>56001-1</ACCTID></BANKACCTFROM>
        <BANKTRANLIST>
        <DTSTART>20261001
        <DTEND>20261031
        <STMTTRN><DTPOSTED>20261005100000[-3:BRT]<TRNAMT>2000.00<FITID>FIT-56-IN<MEMO>REPASSE</STMTTRN>
        <STMTTRN><DTPOSTED>20261010100000[-3:BRT]<TRNAMT>-500.00<FITID>FIT-56-OUT<MEMO>SANEAGO</STMTTRN>
        </BANKTRANLIST>
        <LEDGERBAL><BALAMT>6500.00<DTASOF>20261031</LEDGERBAL>
        </STMTRS></STMTTRNRS></BANKMSGSRSV1>
        </OFX>
        """;
    importacaoService.importar("out-56.ofx", ofx.getBytes(StandardCharsets.ISO_8859_1), null);
    conciliacaoService.conciliarAutomaticamente(conta.getId());

    // 2) REVISOR e SINDICO não podem fechar; REVISOR não pode assinar antes de fechado.
    usuarioAtual.definir(revisor);
    assertThatThrownBy(() -> fechamentoService.fechar(OUTUBRO_2026, null))
        .isInstanceOf(AcessoNegadoException.class);
    assertThatThrownBy(() -> fechamentoService.assinar(OUTUBRO_2026, null))
        .isInstanceOf(CampoInvalidoException.class);

    // 3) FINANCEIRO fecha o mês gravando saldos por conta.
    usuarioAtual.definir(financeiro);
    Fechamento fechado = fechamentoService.fechar(OUTUBRO_2026, "Tudo conferido.");
    assertThat(fechado.getMes()).isEqualTo(LocalDate.of(2026, 10, 1));
    assertThat(fechado.getFechadoPor().getId()).isEqualTo(financeiro.getId());
    assertThat(fechado.isAssinado()).isFalse();
    assertThat(fechado.getSaldos()).contains("Sicoob FIN056").contains("6500.00");
    assertThat(fechamentoService.mesEstaFechado(LocalDate.of(2026, 10, 15))).isTrue();

    // Não fecha duas vezes.
    assertThatThrownBy(() -> fechamentoService.fechar(OUTUBRO_2026, null))
        .isInstanceOf(CampoInvalidoException.class);

    // Ainda NÃO aparece no painel público antes da assinatura do REVISOR.
    assertThat(fechamentoService.listarMesesDisponiveisPainelPublico()).isEmpty();

    // 4) Somente REVISOR assina (FINANCEIRO e SINDICO recebem 403).
    assertThatThrownBy(() -> fechamentoService.assinar(OUTUBRO_2026, null))
        .isInstanceOf(AcessoNegadoException.class);
    usuarioAtual.definir(sindico);
    assertThatThrownBy(() -> fechamentoService.assinar(OUTUBRO_2026, null))
        .isInstanceOf(AcessoNegadoException.class);

    // 5) REVISOR assina -> mês fica disponível ao painel público.
    usuarioAtual.definir(revisor);
    Fechamento assinado = fechamentoService.assinar(OUTUBRO_2026, "Conferido pelo conselho.");
    assertThat(assinado.isAssinado()).isTrue();
    assertThat(assinado.getAssinadoPor().getId()).isEqualTo(revisor.getId());
    assertThat(assinado.getObservacoes()).contains("Conferido pelo conselho.");
    assertThat(fechamentoService.listarMesesDisponiveisPainelPublico())
        .extracting(Fechamento::getMes)
        .containsExactly(LocalDate.of(2026, 10, 1));

    // Não assina duas vezes.
    assertThatThrownBy(() -> fechamentoService.assinar(OUTUBRO_2026, null))
        .isInstanceOf(CampoInvalidoException.class);
  }

  private Despesa criarDespesaPaga(String nf, BigDecimal valor, LocalDate dataPagamento) {
    usuarioAtual.definir(lancador);
    Despesa d =
        despesaService.lancar(
            new DespesaDados(
                fornecedor.getId(),
                categoria.getId(),
                null,
                "Fatura " + nf,
                dataPagamento.withDayOfMonth(1),
                nf,
                LocalDate.of(2026, 10, 2),
                1,
                1,
                dataPagamento,
                null,
                FormaPagamento.BOLETO,
                null,
                OrigemRecurso.PREVISAO_ORCAMENTARIA,
                valor,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                TipoGasto.FIXO,
                null,
                List.of(
                    new AnexoComprovante(
                        TipoComprovante.NF, new ArquivoEnviado("nf.pdf", PDF), null))));
    usuarioAtual.definir(financeiro);
    aprovacaoService.aprovar(d.getId());
    usuarioAtual.definir(lancador);
    return despesaService.marcarComoPaga(d.getId(), dataPagamento, conta.getId(), null);
  }
}
