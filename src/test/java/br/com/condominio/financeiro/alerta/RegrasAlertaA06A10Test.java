package br.com.condominio.financeiro.alerta;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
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
import br.com.condominio.financeiro.despesa.AnexoComprovante;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaDados;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.DespesaService;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.TipoComprovante;
import br.com.condominio.financeiro.despesa.TipoGasto;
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
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes das regras A06 (competência duplicada para mesmo fornecedor e categoria, reproduzindo
 * D0141 e D0188 e liberando contrato em partes da cobertura) e A10 (mesmo SHA-256 em duas despesas)
 * — FIN-037.
 */
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class RegrasAlertaA06A10Test extends IntegracaoTest {

  @Autowired DespesaService despesaService;
  @Autowired AlertaService alertaService;
  @Autowired RegraA06CompetenciaDuplicada a06;
  @Autowired RegraA10ArquivoDuplicadoSha256 a10;
  @Autowired DespesaRepository despesas;
  @Autowired ContratoRepository contratos;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;

  private Fornecedor newLine;
  private Fornecedor brConsorcios;
  private Categoria seguranca;
  private Categoria obraCobertura;
  private Contrato contratoObraEmPartes;

  @BeforeEach
  void prepararBase() {
    Usuario lancador =
        usuarios.save(Usuario.novo("lanc-a06@condominio.com", "Lançador A06", Perfil.LANCADOR));
    usuarioAtual.definir(lancador);

    seguranca = categorias.save(Categoria.nova("Segurança A06", GrupoCategoria.ORDINARIA, false));
    obraCobertura =
        categorias.save(Categoria.nova("Obra Cobertura A06", GrupoCategoria.OBRA, false));

    newLine =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "New Line A06",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    seguranca.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                seguranca,
                SituacaoFornecedor.ATIVO));
    brConsorcios =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "BR Consórcios A06",
                    null,
                    TipoFornecedor.PJ,
                    obraCobertura.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                obraCobertura,
                SituacaoFornecedor.ATIVO));
    contratoObraEmPartes =
        contratos.save(
            Contrato.novo(
                new ContratoDados(
                    brConsorcios.getId(),
                    obraCobertura.getId(),
                    "Financiamento cobertura (2 partes)",
                    null,
                    48,
                    null,
                    null,
                    null,
                    null,
                    true,
                    SituacaoContrato.VIGENTE,
                    null),
                brConsorcios,
                obraCobertura));
  }

  private DespesaDados dados(
      Fornecedor forn,
      Categoria cat,
      Contrato contrato,
      String nf,
      LocalDate competencia,
      int parcela,
      int totalParcelas,
      BigDecimal valor,
      List<AnexoComprovante> anexos) {
    return new DespesaDados(
        forn.getId(),
        cat.getId(),
        contrato == null ? null : contrato.getId(),
        "Despesa " + nf,
        competencia,
        nf,
        competencia.plusDays(5),
        parcela,
        totalParcelas,
        competencia.plusDays(15),
        null,
        FormaPagamento.BOLETO,
        null,
        OrigemRecurso.PREVISAO_ORCAMENTARIA,
        valor,
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        TipoGasto.FIXO,
        null,
        anexos);
  }

  private static List<AnexoComprovante> urlNf(String id) {
    return List.of(
        AnexoComprovante.deUrlExterna(
            TipoComprovante.NF, "https://drive.google.com/open?id=" + id));
  }

  @Test
  void a06_D0141_D0188_disparaParaMesmaCompetenciaELiberaAposCancelamento() {
    assertThat(a06.codigo()).isEqualTo("A06");
    LocalDate jan2026 = LocalDate.of(2026, 1, 1);

    Despesa d0141 =
        despesaService.lancar(
            dados(
                newLine,
                seguranca,
                null,
                "8823",
                jan2026,
                13,
                36,
                new BigDecimal("6067.75"),
                urlNf("d0141")));
    assertThat(a06.avaliar(d0141)).isEmpty();

    Despesa d0188 =
        despesaService.lancar(
            dados(
                newLine,
                seguranca,
                null,
                "10496",
                jan2026,
                14,
                36,
                new BigDecimal("6067.75"),
                urlNf("d0188")));
    assertThat(alertaService.listarPorDespesa(d0188.getId()))
        .extracting(Alerta::getRegra)
        .contains("A06");

    // Cancelando D0141, D0188 deixa de ter outra despesa ativa na mesma competência.
    d0141.cancelar("Cancelada");
    despesas.flush();
    assertThat(a06.avaliar(d0188)).isEmpty();
  }

  @Test
  void a06_contratoDaObraDaCoberturaComPagamentoEmPartesNaoDispara() {
    LocalDate jun2026 = LocalDate.of(2026, 6, 1);

    Despesa parte1 =
        despesaService.lancar(
            dados(
                brConsorcios,
                obraCobertura,
                contratoObraEmPartes,
                "OBRA-P1",
                jun2026,
                19,
                48,
                new BigDecimal("2628.39"),
                urlNf("obra-1")));
    Despesa parte2 =
        despesaService.lancar(
            dados(
                brConsorcios,
                obraCobertura,
                contratoObraEmPartes,
                "OBRA-P2",
                jun2026,
                19,
                48,
                new BigDecimal("22818.20"),
                urlNf("obra-2")));

    assertThat(a06.avaliar(parte1)).isEmpty();
    assertThat(a06.avaliar(parte2)).isEmpty();
    assertThat(alertaService.listarPorDespesa(parte2.getId()))
        .extracting(Alerta::getRegra)
        .doesNotContain("A06");
  }

  @Test
  void a10_disparaQuandoMesmoArquivoSha256EhAnexadoEmDuasDespesasDiferentes() {
    assertThat(a10.codigo()).isEqualTo("A10");
    byte[] mesmoPdf = "%PDF-1.7 mesmo arquivo repetido".getBytes(StandardCharsets.US_ASCII);
    byte[] outroPdf = "%PDF-1.7 arquivo diferente".getBytes(StandardCharsets.US_ASCII);

    Despesa primeira =
        despesaService.lancar(
            dados(
                newLine,
                seguranca,
                null,
                "NF-SHA-1",
                LocalDate.of(2026, 8, 1),
                1,
                1,
                new BigDecimal("500.00"),
                List.of(
                    AnexoComprovante.deArquivo(
                        TipoComprovante.NF, new ArquivoEnviado("nf-agosto.pdf", mesmoPdf)))));
    assertThat(a10.avaliar(primeira)).isEmpty();

    Despesa segundaComMesmoArquivo =
        despesaService.lancar(
            dados(
                newLine,
                seguranca,
                null,
                "NF-SHA-2",
                LocalDate.of(2026, 9, 1),
                1,
                1,
                new BigDecimal("500.00"),
                List.of(
                    AnexoComprovante.deArquivo(
                        TipoComprovante.NF, new ArquivoEnviado("nf-setembro.pdf", mesmoPdf)))));
    assertThat(alertaService.listarPorDespesa(segundaComMesmoArquivo.getId()))
        .extracting(Alerta::getRegra)
        .contains("A10");

    Despesa terceiraComOutroArquivo =
        despesaService.lancar(
            dados(
                newLine,
                seguranca,
                null,
                "NF-SHA-3",
                LocalDate.of(2026, 10, 1),
                1,
                1,
                new BigDecimal("500.00"),
                List.of(
                    AnexoComprovante.deArquivo(
                        TipoComprovante.NF, new ArquivoEnviado("nf-outubro.pdf", outroPdf)))));
    assertThat(a10.avaliar(terceiraComOutroArquivo)).isEmpty();
  }
}
