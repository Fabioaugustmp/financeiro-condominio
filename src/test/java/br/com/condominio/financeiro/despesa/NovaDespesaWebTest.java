package br.com.condominio.financeiro.despesa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria;
import br.com.condominio.financeiro.cadastro.contrato.Contrato;
import br.com.condominio.financeiro.cadastro.contrato.ContratoDados;
import br.com.condominio.financeiro.cadastro.contrato.ContratoRepository;
import br.com.condominio.financeiro.cadastro.contrato.SituacaoContrato;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorDados;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.SituacaoFornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.TipoFornecedor;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Testes web da FIN-030 (Tela Nova despesa: acesso, HTMX, fluxo feliz e erros de bloqueio). */
@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class NovaDespesaWebTest extends IntegracaoTest {

  @Autowired MockMvc mvc;
  @Autowired DespesaRepository despesas;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired ContratoRepository contratos;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;

  private Categoria categoriaOrdinaria;
  private Fornecedor fornecedor;
  private Contrato contrato36;

  @BeforeEach
  void prepararBase() {
    Usuario lancador =
        usuarios.save(Usuario.novo("lanc-nova@condominio.com", "Lançador Nova", Perfil.LANCADOR));
    usuarioAtual.definir(lancador);

    categoriaOrdinaria =
        categorias.save(Categoria.nova("Segurança Nova Web", GrupoCategoria.ORDINARIA, false));
    fornecedor =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "New Line Nova Web",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    categoriaOrdinaria.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                categoriaOrdinaria,
                SituacaoFornecedor.ATIVO));
    contrato36 =
        contratos.save(
            Contrato.novo(
                new ContratoDados(
                    fornecedor.getId(),
                    categoriaOrdinaria.getId(),
                    "Monitoramento 36x Web",
                    new BigDecimal("6500.00"),
                    36,
                    LocalDate.of(2025, 1, 1),
                    null,
                    null,
                    null,
                    false,
                    SituacaoContrato.VIGENTE,
                    null),
                fornecedor,
                categoriaOrdinaria));
  }

  private static MockMultipartFile pdfNf() {
    return new MockMultipartFile(
        "arquivo",
        "nf-teste.pdf",
        "application/pdf",
        "%PDF-1.7 nota fiscal web".getBytes(StandardCharsets.US_ASCII));
  }

  @Test
  void financeiroNaoAcessaNovaDespesaELancadorVeOsDoisBotoes() throws Exception {
    usuarioAtual.definir(Usuario.novo("fin-nova@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    mvc.perform(get("/despesas/nova")).andExpect(status().isForbidden());

    usuarioAtual.definir(usuarios.findByEmail("lanc-nova@condominio.com").orElseThrow());
    var tela = mvc.perform(get("/despesas/nova")).andExpect(status().isOk()).andReturn();
    String html = tela.getResponse().getContentAsString();
    assertThat(html)
        .contains("Enviar para aprovação")
        .contains("Salvar rascunho")
        .contains("Valor total (calculado automaticamente)");
  }

  @Test
  void fragmentosHtmxBuscamFornecedorEPreenchemCategoriaParcelaEValorDoContrato() throws Exception {
    var busca =
        mvc.perform(get("/despesas/nova/fornecedores").param("buscaFornecedor", "New Line Nova"))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(busca.getResponse().getContentAsString()).contains("New Line Nova Web");

    var dadosForn =
        mvc.perform(
                get("/despesas/nova/dados-fornecedor")
                    .param("fornecedorId", String.valueOf(fornecedor.getId())))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(dadosForn.getResponse().getContentAsString())
        .contains("Monitoramento 36x Web")
        .contains("Segurança Nova Web");

    var dadosContrato =
        mvc.perform(
                get("/despesas/nova/dados-contrato")
                    .param("contratoId", String.valueOf(contrato36.getId())))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(dadosContrato.getResponse().getContentAsString())
        // FIN-095: valor no formato brasileiro; o bloco de valores vem fora do alvo (hx-swap-oob).
        .contains("6.500,00")
        .contains("value=\"36\"")
        .contains("id=\"bloco-parcelas\"")
        .contains("id=\"bloco-valores\"")
        .contains("hx-swap-oob=\"true\"");
  }

  @Test
  void aceitaValorComVirgulaEMostraErroEmPortuguesSemPerderOQueFoiDigitado() throws Exception {
    long antes = despesas.count();

    // "6.067,75" e "432,25", como a pessoa digita, são aceitos.
    mvc.perform(
            multipart("/despesas")
                .file(pdfNf())
                .param("acao", "enviar")
                .param("fornecedorId", String.valueOf(fornecedor.getId()))
                .param("categoriaId", String.valueOf(categoriaOrdinaria.getId()))
                .param("descricao", "Monitoramento com vírgula")
                .param("competencia", "2026-10")
                .param("nfNumero", "NF-WEB-VIRG")
                .param("nfData", "2026-10-05")
                .param("parcela", "1")
                .param("totalParcelas", "1")
                .param("vencimento", "2026-10-20")
                .param("formaPagamento", "BOLETO")
                .param("origemRecurso", "PREVISAO_ORCAMENTARIA")
                .param("valorLiquido", "6.067,75")
                .param("issRetido", "432,25")
                .param("federalRetido", "0,00")
                .param("tipoGasto", "FIXO")
                .param("tipoComprovante", "NF"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/despesas/nova"));
    assertThat(despesas.count()).isEqualTo(antes + 1);
    assertThat(despesas.findAll())
        .anyMatch(d ->
            "NF-WEB-VIRG".equals(d.getNfNumero())
                && d.getValorLiquido().compareTo(new BigDecimal("6067.75")) == 0
                && d.getIssRetido().compareTo(new BigDecimal("432.25")) == 0);

    // Valor inválido: mensagem em português e a tela mantém o que foi digitado.
    var erro =
        mvc.perform(
                multipart("/despesas")
                    .param("acao", "enviar")
                    .param("fornecedorId", String.valueOf(fornecedor.getId()))
                    .param("categoriaId", String.valueOf(categoriaOrdinaria.getId()))
                    .param("descricao", "Valor errado")
                    .param("competencia", "2026-10")
                    .param("nfNumero", "NF-WEB-ERRO")
                    .param("nfData", "2026-10-05")
                    .param("parcela", "1")
                    .param("totalParcelas", "1")
                    .param("formaPagamento", "PIX")
                    .param("origemRecurso", "SALDO_EM_CONTA")
                    .param("valorLiquido", "150,0x")
                    .param("issRetido", "1.000,50")
                    .param("tipoGasto", "EVENTUAL"))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(erro.getResponse().getContentAsString())
        .contains("Informe um valor em reais, por exemplo 1.234,56.")
        .doesNotContain("Failed to convert")
        .contains("value=\"150,0x\"")
        .contains("value=\"1.000,50\"")
        .contains("value=\"2026-10-05\"")
        .contains("value=\"NF-WEB-ERRO\"");
    assertThat(despesas.count()).isEqualTo(antes + 1);
  }

  @Test
  void fluxoFelizEnviaParaAprovacaoESalvaRascunho() throws Exception {
    long antes = despesas.count();

    mvc.perform(
            multipart("/despesas")
                .file(pdfNf())
                .param("acao", "enviar")
                .param("fornecedorId", String.valueOf(fornecedor.getId()))
                .param("categoriaId", String.valueOf(categoriaOrdinaria.getId()))
                .param("contratoId", String.valueOf(contrato36.getId()))
                .param("descricao", "Monitoramento mensal 10/2026")
                .param("competencia", "2026-10")
                .param("nfNumero", "NF-WEB-1")
                .param("nfData", "2026-10-05")
                .param("parcela", "1")
                .param("totalParcelas", "36")
                .param("vencimento", "2026-10-20")
                .param("formaPagamento", "BOLETO")
                .param("origemRecurso", "PREVISAO_ORCAMENTARIA")
                .param("valorLiquido", "6067.75")
                .param("issRetido", "432.25")
                .param("federalRetido", "0")
                .param("tipoGasto", "FIXO")
                .param("tipoComprovante", "NF"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/despesas/nova"));

    // Rascunho sem comprovante também salva.
    mvc.perform(
            multipart("/despesas")
                .param("acao", "rascunho")
                .param("fornecedorId", String.valueOf(fornecedor.getId()))
                .param("categoriaId", String.valueOf(categoriaOrdinaria.getId()))
                .param("descricao", "Rascunho sem NF")
                .param("competencia", "2026-11")
                .param("parcela", "1")
                .param("totalParcelas", "1")
                .param("formaPagamento", "PIX")
                .param("origemRecurso", "SALDO_EM_CONTA")
                .param("valorLiquido", "100.00")
                .param("tipoGasto", "EVENTUAL"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/despesas/nova"));

    assertThat(despesas.count()).isEqualTo(antes + 2);
  }

  @Test
  void exibeErrosDeBloqueioPorCampoParaB01B03B04B05B06B07B08EB11() throws Exception {
    // Primeiro grava uma despesa válida para provocar B04 na segunda tentativa.
    mvc.perform(
            multipart("/despesas")
                .file(pdfNf())
                .param("acao", "enviar")
                .param("fornecedorId", String.valueOf(fornecedor.getId()))
                .param("categoriaId", String.valueOf(categoriaOrdinaria.getId()))
                .param("descricao", "Despesa base B04")
                .param("competencia", "2026-10")
                .param("nfNumero", "NF-DUP-WEB")
                .param("nfData", "2026-10-05")
                .param("parcela", "1")
                .param("totalParcelas", "1")
                .param("formaPagamento", "BOLETO")
                .param("origemRecurso", "SALDO_EM_CONTA")
                .param("valorLiquido", "500.00")
                .param("tipoGasto", "EVENTUAL")
                .param("tipoComprovante", "NF"))
        .andExpect(status().is3xxRedirection());

    // B01 + B03 + B05 + B07 + B08 combinados numa única submissão inválida.
    var errosMultiplos =
        mvc.perform(
                multipart("/despesas")
                    .param("acao", "enviar")
                    .param("fornecedorId", String.valueOf(fornecedor.getId()))
                    .param("categoriaId", String.valueOf(categoriaOrdinaria.getId()))
                    .param("descricao", "Despesa com vários bloqueios")
                    .param("competencia", "2026-10")
                    .param("nfNumero", "NF-ERROS")
                    .param("nfData", "0226-02-04")
                    .param("parcela", "4")
                    .param("totalParcelas", "3")
                    .param("formaPagamento", "BOLETO")
                    .param("origemRecurso", "FUNDO_RESERVA")
                    .param("valorLiquido", "0")
                    .param("tipoGasto", "EVENTUAL"))
            .andExpect(status().isOk())
            .andReturn();
    String htmlErros = errosMultiplos.getResponse().getContentAsString();
    assertThat(htmlErros)
        .contains("Informe um valor líquido maior que zero.")
        .contains("fora do intervalo aceito")
        .contains("A parcela deve ficar entre 1 e 3.")
        .contains("não permite uso do fundo de reserva")
        .contains("Anexe pelo menos uma nota fiscal (NF) ou boleto");

    // B04 (NF duplicada) + B06 (1/1 num contrato de 36) + B11 (valor > 1% diferente sem
    // justificativa).
    var errosContrato =
        mvc.perform(
                multipart("/despesas")
                    .file(pdfNf())
                    .param("acao", "enviar")
                    .param("fornecedorId", String.valueOf(fornecedor.getId()))
                    .param("categoriaId", String.valueOf(categoriaOrdinaria.getId()))
                    .param("contratoId", String.valueOf(contrato36.getId()))
                    .param("descricao", "Despesa duplicada e divergente")
                    .param("competencia", "2026-10")
                    .param("nfNumero", "NF-DUP-WEB")
                    .param("nfData", "2026-10-05")
                    .param("parcela", "1")
                    .param("totalParcelas", "1")
                    .param("formaPagamento", "BOLETO")
                    .param("origemRecurso", "PREVISAO_ORCAMENTARIA")
                    .param("valorLiquido", "8000.00")
                    .param("tipoGasto", "FIXO")
                    .param("tipoComprovante", "NF"))
            .andExpect(status().isOk())
            .andReturn();
    String htmlContrato = errosContrato.getResponse().getContentAsString();
    assertThat(htmlContrato)
        .contains("Esta NF já foi lançada para este fornecedor nesta parcela.")
        .contains("Este contrato tem 36 parcelas.")
        .contains("difere mais de 1%");
  }
}
