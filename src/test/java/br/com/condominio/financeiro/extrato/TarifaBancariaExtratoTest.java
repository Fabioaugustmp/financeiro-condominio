package br.com.condominio.financeiro.extrato;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.IntegracaoTest;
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
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.despesa.ComprovanteRepository;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaDados;
import br.com.condominio.financeiro.despesa.DespesaService;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import br.com.condominio.financeiro.despesa.TipoGasto;
import br.com.condominio.financeiro.despesa.regras.ValidacaoDespesaException;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes da FIN-054: tarifa bancária identificada no extrato vira despesa na categoria "Tarifas
 * bancárias" já conciliada e sem comprovante (exceção documentada à regra B08).
 */
@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class TarifaBancariaExtratoTest extends IntegracaoTest {

  @Autowired MockMvc mvc;
  @Autowired ImportacaoExtratoService importacaoService;
  @Autowired ConciliacaoService conciliacaoService;
  @Autowired DespesaService despesaService;
  @Autowired LancamentoExtratoRepository lancamentos;
  @Autowired ComprovanteRepository comprovantes;
  @Autowired ContaRepository contas;
  @Autowired CategoriaRepository categorias;
  @Autowired FornecedorRepository fornecedores;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;

  private Usuario financeiro;
  private Usuario lancador;
  private Conta contaSicoob;
  private Categoria categoriaTarifas;
  private Fornecedor bancoSicoob;

  @BeforeEach
  void preparar() {
    financeiro =
        usuarios.save(Usuario.novo("fin-054@condominio.com", "Financeiro 054", Perfil.FINANCEIRO));
    lancador =
        usuarios.save(Usuario.novo("lanc-054@condominio.com", "Lançador 054", Perfil.LANCADOR));
    contaSicoob =
        contas.save(
            Conta.nova(
                new ContaDados(
                    "Sicoob FIN054",
                    "Sicoob",
                    "4340",
                    "54001-1",
                    TipoConta.CORRENTE,
                    new BigDecimal("10000.00"),
                    LocalDate.of(2025, 1, 1))));
    categoriaTarifas =
        categorias
            .findByNomeIgnoreCase(ConciliacaoService.CATEGORIA_TARIFAS_BANCARIAS)
            .orElseGet(() ->
                categorias.save(
                    Categoria.nova(
                        ConciliacaoService.CATEGORIA_TARIFAS_BANCARIAS,
                        GrupoCategoria.ORDINARIA,
                        false)));
    bancoSicoob =
        fornecedores
            .findByNomeIgnoreCase("Banco Sicoob")
            .orElseGet(() ->
                fornecedores.save(
                    Fornecedor.novo(
                        new FornecedorDados(
                            "Banco Sicoob",
                            null,
                            TipoFornecedor.PJ,
                            categoriaTarifas.getId(),
                            null,
                            SituacaoFornecedor.ATIVO),
                        categoriaTarifas,
                        SituacaoFornecedor.ATIVO)));
  }

  @Test
  void tarifaDoExtratoViraDespesaConciliadaSemComprovanteESemViolarB08() throws Exception {
    usuarioAtual.definir(financeiro);
    String ofx =
        """
        OFXHEADER:100
        DATA:OFXSGML
        CHARSET:1252
        <OFX>
        <BANKMSGSRSV1><STMTTRNRS><STMTRS>
        <BANKACCTFROM><ACCTID>54001-1</ACCTID></BANKACCTFROM>
        <BANKTRANLIST>
        <STMTTRN><DTPOSTED>20261015100000[-3:BRT]<TRNAMT>-42.90<FITID>FIT-TAR-1<MEMO>TARIFA MANUTENÇÃO CONTA</STMTTRN>
        <STMTTRN><DTPOSTED>20261016100000[-3:BRT]<TRNAMT>-12.00<FITID>FIT-TAR-2<MEMO>TAR TED ENVIADA</STMTTRN>
        <STMTTRN><DTPOSTED>20261017100000[-3:BRT]<TRNAMT>-350.00<FITID>FIT-COMUM<MEMO>PIX FORNECEDOR QUALQUER</STMTTRN>
        </BANKTRANLIST>
        <LEDGERBAL><BALAMT>9595.10<DTASOF>20261031</LEDGERBAL>
        </STMTRS></STMTTRNRS></BANKMSGSRSV1>
        </OFX>
        """;
    importacaoService.importar("out-54.ofx", ofx.getBytes(StandardCharsets.ISO_8859_1), null);
    conciliacaoService.conciliarAutomaticamente(contaSicoob.getId());

    // Tela exibe botão "Gerar despesa de tarifa" para lançamentos que casam com os termos
    // configurados.
    mvc.perform(get("/conciliacao").param("contaId", contaSicoob.getId().toString()))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Gerar despesa de tarifa")));

    LancamentoExtrato lancTarifa1 = buscarPorFitid("FIT-TAR-1");
    LancamentoExtrato lancTarifa2 = buscarPorFitid("FIT-TAR-2");
    LancamentoExtrato lancComum = buscarPorFitid("FIT-COMUM");

    // 1) Gera tarifa via endpoint web.
    mvc.perform(
            post("/conciliacao/" + lancTarifa1.getId() + "/gerar-tarifa")
                .param("contaId", contaSicoob.getId().toString()))
        .andExpect(status().is3xxRedirection())
        .andExpect(flash().attributeExists("mensagem"));

    LancamentoExtrato tar1Atualizado = lancamentos.findById(lancTarifa1.getId()).orElseThrow();
    assertThat(tar1Atualizado.getStatusConciliacao()).isEqualTo(StatusConciliacao.CONCILIADO);
    Despesa despesaTarifa = tar1Atualizado.getDespesa();
    assertThat(despesaTarifa).isNotNull();
    assertThat(despesaTarifa.getStatus()).isEqualTo(StatusDespesa.CONCILIADA);
    assertThat(despesaTarifa.getCategoria().getNome())
        .isEqualTo(ConciliacaoService.CATEGORIA_TARIFAS_BANCARIAS);
    assertThat(despesaTarifa.getFornecedor().getId()).isEqualTo(bancoSicoob.getId());
    assertThat(despesaTarifa.getValorLiquido()).isEqualByComparingTo("42.90");
    assertThat(despesaTarifa.getValorTotal()).isEqualByComparingTo("42.90");
    assertThat(comprovantes.findByDespesaIdOrderByIdAsc(despesaTarifa.getId())).isEmpty();

    // 2) Gera a segunda tarifa ("TAR ") diretamente via serviço.
    Despesa despesaTar2 = conciliacaoService.gerarDespesaTarifa(lancTarifa2.getId());
    assertThat(despesaTar2.getStatus()).isEqualTo(StatusDespesa.CONCILIADA);
    assertThat(despesaTar2.getValorLiquido()).isEqualByComparingTo("12.00");

    // 3) Saída comum (que não é tarifa) não pode usar o fluxo de tarifa sem comprovante.
    assertThatThrownBy(() -> conciliacaoService.gerarDespesaTarifa(lancComum.getId()))
        .isInstanceOf(CampoInvalidoException.class);

    // 4) Confirma que a regra B08 continua bloqueando despesas normais sem comprovante.
    usuarioAtual.definir(lancador);
    assertThatThrownBy(() ->
            despesaService.lancar(
                new DespesaDados(
                    bancoSicoob.getId(),
                    categoriaTarifas.getId(),
                    null,
                    "Despesa manual sem comprovante",
                    LocalDate.of(2026, 10, 1),
                    null,
                    null,
                    1,
                    1,
                    LocalDate.of(2026, 10, 17),
                    null,
                    FormaPagamento.PIX,
                    contaSicoob.getId(),
                    OrigemRecurso.SALDO_EM_CONTA,
                    new BigDecimal("350.00"),
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    TipoGasto.EVENTUAL,
                    null,
                    List.of())))
        .isInstanceOf(ValidacaoDespesaException.class)
        .satisfies(ex ->
            assertThat(((ValidacaoDespesaException) ex).getViolacoes())
                .anyMatch(v -> "B08".equals(v.regra())));
  }

  private LancamentoExtrato buscarPorFitid(String fitid) {
    return lancamentos.findDetalhados(contaSicoob.getId()).stream()
        .filter(l -> fitid.equals(l.getFitid()))
        .findFirst()
        .orElseThrow();
  }
}
