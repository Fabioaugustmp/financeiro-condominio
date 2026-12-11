package br.com.condominio.financeiro.extrato;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import br.com.condominio.financeiro.despesa.AnexoComprovante;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaDados;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.DespesaService;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import br.com.condominio.financeiro.despesa.TipoComprovante;
import br.com.condominio.financeiro.despesa.TipoGasto;
import br.com.condominio.financeiro.entrada.Entrada;
import br.com.condominio.financeiro.entrada.EntradaDados;
import br.com.condominio.financeiro.entrada.EntradaService;
import br.com.condominio.financeiro.entrada.FormaRecebimento;
import br.com.condominio.financeiro.entrada.OrigemEntrada;
import br.com.condominio.financeiro.entrada.TransferenciaDados;
import br.com.condominio.financeiro.entrada.TransferenciaInterna;
import br.com.condominio.financeiro.entrada.TransferenciaInternaService;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Testes web da FIN-052: tela de conciliação, vínculo manual com motivo e criação de despesa. */
@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class ConciliacaoWebTest extends IntegracaoTest {

  private static final byte[] PDF = "%PDF-1.4\n% fin052\n".getBytes(StandardCharsets.US_ASCII);

  @Autowired MockMvc mvc;
  @Autowired ImportacaoExtratoService importacaoService;
  @Autowired LancamentoExtratoRepository lancamentos;
  @Autowired DespesaService despesaService;
  @Autowired DespesaRepository despesas;
  @Autowired AprovacaoService aprovacaoService;
  @Autowired EntradaService entradaService;
  @Autowired TransferenciaInternaService transferenciaService;
  @Autowired AlcadaRepository alcadas;
  @Autowired ContaRepository contas;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired JdbcTemplate jdbc;

  private Usuario lancador;
  private Usuario financeiro;
  private Conta contaSicoob;
  private Conta contaMp;
  private Categoria categoria;
  private Fornecedor fornecedor;

  @BeforeEach
  void preparar() {
    jdbc.execute("DELETE FROM alcada");
    alcadas.save(
        Alcada.nova(
            new BigDecimal("2000.00"),
            new BigDecimal("20000.00"),
            LocalDate.of(2025, 1, 1),
            null,
            null));
    lancador = usuarios.save(Usuario.novo("lanc-052@condominio.com", "Lançador", Perfil.LANCADOR));
    financeiro =
        usuarios.save(
            Usuario.novo("fin-052@condominio.com", "Financeiro Titular", Perfil.FINANCEIRO));
    contaSicoob =
        contas.save(
            Conta.nova(
                new ContaDados(
                    "Sicoob FIN052",
                    "Sicoob",
                    "4340",
                    "52001-9",
                    TipoConta.CORRENTE,
                    new BigDecimal("10000.00"),
                    LocalDate.of(2025, 1, 1))));
    contaMp =
        contas.save(
            Conta.nova(
                new ContaDados(
                    "Mercado Pago FIN052",
                    "Mercado Pago",
                    null,
                    "mp-052",
                    TipoConta.CARTEIRA_DIGITAL,
                    BigDecimal.ZERO,
                    LocalDate.of(2025, 1, 1))));
    categoria = categorias.save(Categoria.nova("Energia FIN052", GrupoCategoria.ORDINARIA, false));
    fornecedor =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Equatorial FIN052",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    categoria.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                categoria,
                SituacaoFornecedor.ATIVO));
  }

  @Test
  void telaConciliacaoEVinculoManualComMotivoAutorEMetodoManual() throws Exception {
    Despesa d1 = criarDespesaPaga("NF-52A", new BigDecimal("126.35"), LocalDate.of(2026, 10, 16));
    Despesa d2 = criarDespesaPaga("NF-52B", new BigDecimal("126.35"), LocalDate.of(2026, 10, 16));

    usuarioAtual.definir(lancador);
    Entrada entrada =
        entradaService.lancar(
            new EntradaDados(
                LocalDate.of(2026, 10, 1),
                contaSicoob.getId(),
                "Morador 101",
                FormaRecebimento.PIX,
                OrigemEntrada.RESERVA_AREA_COMUM,
                "Reserva churrasqueira",
                new BigDecimal("250.00"),
                LocalDate.of(2026, 10, 1),
                null));
    TransferenciaInterna transf =
        transferenciaService.registrar(
            new TransferenciaDados(
                LocalDate.of(2026, 10, 1),
                LocalDate.of(2026, 10, 1),
                contaSicoob.getId(),
                contaMp.getId(),
                new BigDecimal("400.00"),
                BigDecimal.ZERO,
                "Recarga MP",
                null));

    // LANCADOR não acessa /conciliacao.
    mvc.perform(get("/conciliacao")).andExpect(status().isForbidden());

    usuarioAtual.definir(financeiro);
    String ofx =
        """
        OFXHEADER:100
        DATA:OFXSGML
        CHARSET:1252
        <OFX>
        <BANKMSGSRSV1><STMTTRNRS><STMTRS>
        <BANKACCTFROM><ACCTID>52001-9</ACCTID></BANKACCTFROM>
        <BANKTRANLIST>
        <STMTTRN><DTPOSTED>20261016100000[-3:BRT]<TRNAMT>-126.35<FITID>FIT-AMB<MEMO>BOLETO EQUATORIAL</STMTTRN>
        <STMTTRN><DTPOSTED>20261020100000[-3:BRT]<TRNAMT>250.00<FITID>FIT-ENT-MAN<MEMO>PIX MORADOR TARDIO</STMTTRN>
        <STMTTRN><DTPOSTED>20261020100000[-3:BRT]<TRNAMT>-400.00<FITID>FIT-TRF-MAN<MEMO>PIX MP TARDIO</STMTTRN>
        <STMTTRN><DTPOSTED>20261021100000[-3:BRT]<TRNAMT>-350.00<FITID>FIT-SEM<MEMO>PIX SEM LANCAMENTO</STMTTRN>
        </BANKTRANLIST>
        <LEDGERBAL><BALAMT>9373.65<DTASOF>20261031</LEDGERBAL>
        </STMTRS></STMTTRNRS></BANKMSGSRSV1>
        </OFX>
        """;
    importacaoService.importar("out-52.ofx", ofx.getBytes(StandardCharsets.ISO_8859_1), null);

    // Dispara conciliação automática pela tela.
    mvc.perform(post("/conciliacao/automatica").param("contaId", contaSicoob.getId().toString()))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/conciliacao?contaId=" + contaSicoob.getId()))
        .andExpect(flash().attributeExists("mensagem"));

    // Tela mostra seções Ambíguos (com D1 e D2) e Sem lançamento (com link Criar despesa).
    mvc.perform(get("/conciliacao").param("contaId", contaSicoob.getId().toString()))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("1 para escolher")))
        .andExpect(content().string(containsString("3 pendentes")))
        .andExpect(content().string(containsString(d1.getCodigo())))
        .andExpect(content().string(containsString(d2.getCodigo())))
        .andExpect(content().string(containsString("Criar despesa")))
        // FIN-096: cada candidata tem o botão "Este", que envia a despesa escolhida.
        .andExpect(
            content().string(containsString("name=\"despesaId\" value=\"" + d1.getId() + "\"")))
        .andExpect(
            content().string(containsString("name=\"despesaId\" value=\"" + d2.getId() + "\"")))
        .andExpect(content().string(containsString("Motivo da escolha")));

    LancamentoExtrato lancAmbiguo = buscarPorFitid("FIT-AMB");
    LancamentoExtrato lancEnt = buscarPorFitid("FIT-ENT-MAN");
    LancamentoExtrato lancTrf = buscarPorFitid("FIT-TRF-MAN");
    LancamentoExtrato lancSem = buscarPorFitid("FIT-SEM");

    // Vínculo manual sem motivo é rejeitado.
    mvc.perform(
            post("/conciliacao/" + lancAmbiguo.getId() + "/vincular-despesa")
                .param("despesaId", d1.getId().toString())
                .param("motivo", "   "))
        .andExpect(status().is3xxRedirection())
        .andExpect(flash().attributeExists("erro"));

    // Vínculo manual com motivo grava MANUAL, autor e motivo e marca despesa CONCILIADA.
    mvc.perform(
            post("/conciliacao/" + lancAmbiguo.getId() + "/vincular-despesa")
                .param("despesaId", d1.getId().toString())
                .param("motivo", "Confere com o código de barras do Bloco A"))
        .andExpect(status().is3xxRedirection())
        .andExpect(flash().attributeExists("mensagem"));

    LancamentoExtrato atualizado = lancamentos.findById(lancAmbiguo.getId()).orElseThrow();
    assertThat(atualizado.getStatusConciliacao()).isEqualTo(StatusConciliacao.CONCILIADO);
    assertThat(atualizado.getMetodo()).isEqualTo(MetodoConciliacao.MANUAL);
    assertThat(atualizado.getConciliadoPor().getId()).isEqualTo(financeiro.getId());
    assertThat(atualizado.getMotivoManual()).isEqualTo("Confere com o código de barras do Bloco A");
    assertThat(despesas.findById(d1.getId()).orElseThrow().getStatus())
        .isEqualTo(StatusDespesa.CONCILIADA);

    // Vínculo manual de entrada, transferência e ignorar.
    mvc.perform(
            post("/conciliacao/" + lancEnt.getId() + "/vincular-entrada")
                .param("entradaId", entrada.getId().toString())
                .param("motivo", "Compensou fora da janela de 3 dias"))
        .andExpect(status().is3xxRedirection())
        .andExpect(flash().attributeExists("mensagem"));

    mvc.perform(
            post("/conciliacao/" + lancTrf.getId() + "/vincular-transferencia")
                .param("transferenciaId", transf.getId().toString())
                .param("motivo", "TED processada depois"))
        .andExpect(status().is3xxRedirection())
        .andExpect(flash().attributeExists("mensagem"));

    mvc.perform(
            post("/conciliacao/" + lancSem.getId() + "/ignorar")
                .param("motivo", "Estornado pelo banco no mesmo dia"))
        .andExpect(status().is3xxRedirection())
        .andExpect(flash().attributeExists("mensagem"));

    assertThat(lancamentos.findById(lancSem.getId()).orElseThrow().getStatusConciliacao())
        .isEqualTo(StatusConciliacao.IGNORADO);

    // Link "Criar despesa" pré-preenche a tela /despesas/nova.
    usuarioAtual.definir(lancador);
    mvc.perform(
            get("/despesas/nova")
                .param("valor", "350.00")
                .param("dataPagamento", "2026-10-21")
                .param("contaId", contaSicoob.getId().toString())
                .param("descricao", "PIX SEM LANCAMENTO"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("PIX SEM LANCAMENTO")))
        .andExpect(content().string(containsString("350,00")));
  }

  private LancamentoExtrato buscarPorFitid(String fitid) {
    return lancamentos.findDetalhados(contaSicoob.getId()).stream()
        .filter(l -> fitid.equals(l.getFitid()))
        .findFirst()
        .orElseThrow();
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
                LocalDate.of(2026, 10, 1),
                nf,
                LocalDate.of(2026, 10, 2),
                1,
                1,
                dataPagamento,
                null,
                FormaPagamento.DEBITO_AUTOMATICO,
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
    return despesaService.marcarComoPaga(d.getId(), dataPagamento, contaSicoob.getId(), null);
  }
}
