package br.com.condominio.financeiro.cadastro.contrato;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaDados;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaService;
import br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorDados;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorService;
import br.com.condominio.financeiro.cadastro.fornecedor.SituacaoFornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.TipoFornecedor;
import br.com.condominio.financeiro.comum.AcessoNegadoException;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

@Import(UsuarioAtualFixoConfig.class)
class ContratoServiceTest extends IntegracaoTest {

  @Autowired ContratoService servico;
  @Autowired FornecedorService fornecedores;
  @Autowired CategoriaService categorias;
  @Autowired UsuarioAtualFixo usuarioAtual;

  private static Long fornecedorId;
  private static Long categoriaId;

  @BeforeEach
  void financeiro() {
    usuarioAtual.definir(
        Usuario.novo("fin-contrato@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    if (fornecedorId == null) {
      fornecedorId =
          fornecedores
              .criar(
                  new FornecedorDados(
                      "Monitoramento Contrato Teste",
                      "97458533000153",
                      TipoFornecedor.PJ,
                      null,
                      null,
                      SituacaoFornecedor.ATIVO))
              .getId();
      categoriaId =
          categorias
              .criar(
                  new CategoriaDados("Monitoramento Teste", GrupoCategoria.MANUTENCAO, false, true))
              .getId();
    }
  }

  private static ArquivoEnviado pdf() {
    return new ArquivoEnviado(
        "contrato.pdf", "%PDF-1.7 contrato".getBytes(StandardCharsets.US_ASCII));
  }

  private static ContratoDados dados(
      String objeto, LocalDate inicio, LocalDate fim, ArquivoEnviado arquivo) {
    return new ContratoDados(
        fornecedorId,
        categoriaId,
        objeto,
        new BigDecimal("4500.00"),
        36,
        inicio,
        fim,
        "IPCA",
        LocalDate.of(2026, 1, 1),
        false,
        SituacaoContrato.VIGENTE,
        arquivo);
  }

  @Test
  void criarComPdfGuardaChaveENomeDoArquivo() {
    Contrato c =
        servico.criar(dados("Monitoramento teste PDF", LocalDate.of(2025, 1, 1), null, pdf()));

    assertThat(c.getArquivoChave()).endsWith(".pdf");
    assertThat(c.getArquivoNome()).isEqualTo("contrato.pdf");
    assertThat(c.getValorMensalReferencia()).isEqualByComparingTo("4500.00");
  }

  @Test
  void semPdfNaCriacaoERecusadoNoCampoArquivo() {
    assertThatThrownBy(
            () -> servico.criar(dados("Sem PDF teste", LocalDate.of(2025, 1, 1), null, null)))
        .isInstanceOfSatisfying(
            CampoInvalidoException.class, e -> assertThat(e.getCampo()).isEqualTo("arquivo"));
  }

  @Test
  void imagemNoLugarDoPdfERecusada() {
    ArquivoEnviado jpg =
        new ArquivoEnviado("foto.jpg", new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1, 2});

    assertThatThrownBy(
            () -> servico.criar(dados("Foto no lugar teste", LocalDate.of(2025, 1, 1), null, jpg)))
        .isInstanceOfSatisfying(
            CampoInvalidoException.class,
            e -> {
              assertThat(e.getCampo()).isEqualTo("arquivo");
              assertThat(e.getMessage()).isEqualTo("O contrato precisa ser um arquivo PDF.");
            });
  }

  @Test
  void fimAntesDoInicioERecusadoNoCampoFim() {
    assertThatThrownBy(() ->
            servico.criar(
                dados(
                    "Fim antes teste", LocalDate.of(2025, 6, 1), LocalDate.of(2025, 1, 1), pdf())))
        .isInstanceOfSatisfying(
            CampoInvalidoException.class, e -> assertThat(e.getCampo()).isEqualTo("fim"));
  }

  @Test
  void edicaoSemNovoPdfMantemOArquivoAnterior() {
    Contrato c =
        servico.criar(dados("Mantem arquivo teste", LocalDate.of(2025, 1, 1), null, pdf()));
    String chaveAntiga = c.getArquivoChave();

    Contrato editado =
        servico.alterar(
            c.getId(), dados("Mantem arquivo teste", LocalDate.of(2025, 1, 1), null, null));

    assertThat(editado.getArquivoChave()).isEqualTo(chaveAntiga);
  }

  @Test
  void lancadorNaoCriaContrato() {
    usuarioAtual.definir(Usuario.novo("lanc-contrato@condominio.com", "Lançador", Perfil.LANCADOR));

    assertThatThrownBy(
            () -> servico.criar(dados("Lancador teste", LocalDate.of(2025, 1, 1), null, pdf())))
        .isInstanceOf(AcessoNegadoException.class);
  }
}
