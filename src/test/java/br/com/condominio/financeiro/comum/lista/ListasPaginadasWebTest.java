package br.com.condominio.financeiro.comum.lista;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Padrão de lista (FIN-100 a FIN-102) em cada tela: segunda página no banco, ordenação por coluna,
 * um filtro, busca sem acento nem maiúscula e ordem inválida caindo na ordem padrão sem erro.
 *
 * <p>Cada tela recebe 30 registros com "Zêta" no nome (com acento). A busca por "zeta" isola esses
 * registros dos demais da base e prova que acento e maiúscula não importam.
 */
@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class ListasPaginadasWebTest extends IntegracaoTest {

  private static final int N = 30;
  private static final long BASE = 9_000_000L;
  private static final String SEGUNDA_PAGINA =
      "Mostrando <span class=\"font-semibold\">26–30</span>";
  private static final String PRIMEIRA_PAGINA =
      "Mostrando <span class=\"font-semibold\">1–25</span>";

  @Autowired MockMvc mvc;
  @Autowired JdbcTemplate jdbc;
  @Autowired UsuarioAtualFixo usuarioAtual;

  @BeforeEach
  void criarDados() {
    for (int i = 1; i <= N; i++) {
      String nn = String.format("%02d", i);
      jdbc.update(
          "INSERT INTO categoria (id, nome, grupo, permite_fundo_reserva, ativa, criado_em)"
              + " VALUES (?, ?, ?, false, ?, now())",
          BASE + i,
          "Categoria Zêta " + nn,
          i % 2 == 0 ? "MANUTENCAO" : "ORDINARIA",
          i > 5);
      jdbc.update(
          "INSERT INTO fornecedor (id, nome, tipo, situacao, criado_em)"
              + " VALUES (?, ?, ?, 'ATIVO', now())",
          BASE + i,
          "Fornecedor Zêta " + nn,
          i % 2 == 0 ? "PJ" : "PF");
      jdbc.update(
          "INSERT INTO conta (id, nome, banco, tipo, saldo_inicial, data_saldo_inicial, criado_em)"
              + " VALUES (?, ?, 'Banco Teste', ?, ?, DATE '2026-01-01', now())",
          BASE + i,
          "Conta Zêta " + nn,
          i % 3 == 0 ? "CARTEIRA_DIGITAL" : "CORRENTE",
          i * 100);
      jdbc.update(
          "INSERT INTO usuario (id, email, nome, perfil, ativo, criado_em)"
              + " VALUES (?, ?, ?, ?, true, now())",
          BASE + i,
          "zeta." + nn + "@teste.com",
          "Usuário Zêta " + nn,
          i % 2 == 0 ? "REVISOR" : "LANCADOR");
    }
    for (int i = 1; i <= N; i++) {
      String nn = String.format("%02d", i);
      jdbc.update(
          "INSERT INTO contrato (id, fornecedor_id, categoria_id, objeto, valor_mensal_referencia,"
              + " inicio, situacao, criado_em) VALUES (?, ?, ?, ?, ?, DATE '2026-01-01', ?, now())",
          BASE + i,
          BASE + i,
          BASE + i,
          "Contrato Zêta " + nn,
          i * 10,
          i <= 10 ? "ENCERRADO" : "VIGENTE");
      jdbc.update(
          "INSERT INTO entrada (id, codigo, data, conta_id, pagante, forma_recebimento, origem,"
              + " descricao, valor, competencia, status, criado_em) VALUES (?, ?, ?, ?, ?, 'PIX', ?,"
              + " 'Entrada de teste', ?, DATE '2026-10-01', 'LANCADA', now())",
          BASE + i,
          "EZ0" + nn,
          java.sql.Date.valueOf("2026-10-" + nn),
          BASE + 1,
          "Pagante Zêta " + nn,
          i % 3 == 0 ? "GARANTIDORA_ADIANTAMENTO" : "GARANTIDORA_REPASSE",
          i * 100);
      jdbc.update(
          "INSERT INTO transferencia_interna (id, codigo, data, competencia, conta_origem_id,"
              + " conta_destino_id, valor, tarifa, motivo, status, criado_em)"
              + " VALUES (?, ?, ?, DATE '2026-10-01', ?, ?, ?, 0, ?, 'LANCADA', now())",
          BASE + i,
          "TZ0" + nn,
          java.sql.Date.valueOf("2026-10-" + nn),
          i % 2 == 0 ? BASE + 1 : BASE + 2,
          i % 2 == 0 ? BASE + 3 : BASE + 4,
          i * 10,
          "Transferência Zêta " + nn);
      jdbc.update(
          "INSERT INTO importacao_extrato (id, conta_id, arquivo_nome, arquivo_chave, sha256,"
              + " total_lancamentos, novos_lancamentos, importado_em)"
              + " VALUES (?, ?, ?, 'chave', ?, ?, 0, TIMESTAMPTZ '2026-10-01 00:00:00-03' + ?"
              + " * INTERVAL '1 hour')",
          BASE + i,
          i % 2 == 0 ? BASE + 2 : BASE + 1,
          "extrato-zêta-" + nn + ".ofx",
          "sha" + nn,
          i,
          i);
      jdbc.update(
          "INSERT INTO despesa (id, codigo, data_lancamento, fornecedor_id, categoria_id, descricao,"
              + " competencia, vencimento, parcela, total_parcelas, forma_pagamento, origem_recurso,"
              + " valor_liquido, valor_total, tipo_gasto, status, criado_em) VALUES (?, ?,"
              + " DATE '2026-10-01', ?, ?, ?, DATE '2026-10-01', ?, 1, 1, 'PIX', 'SALDO_EM_CONTA',"
              + " ?, ?, 'EVENTUAL', 'APROVADA', now())",
          BASE + i,
          "DZ0" + nn,
          BASE + i,
          BASE + (i % 2 == 0 ? 2 : 1),
          "Despesa Zêta " + nn,
          java.sql.Date.valueOf((i <= 15 ? "2020-01-" : "2099-01-") + nn),
          i * 100,
          i * 100);
      jdbc.update(
          "INSERT INTO alerta (id, despesa_id, regra, mensagem, criado_em)"
              + " VALUES (?, ?, ?, ?, TIMESTAMPTZ '2026-10-01 00:00:00-03' + ? * INTERVAL '1 hour')",
          BASE + i,
          BASE + i,
          i % 2 == 0 ? "A03" : "A01",
          "Alerta Zêta " + nn,
          i);
    }
    usuarioAtual.definir(
        Usuario.novo("fin-listas@condominio.com", "Financeiro", Perfil.FINANCEIRO));
  }

  private String html(MockHttpServletRequestBuilder req) throws Exception {
    return mvc.perform(req)
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString();
  }

  /**
   * Busca por "zeta" (sem acento, minúscula) acha os 30 registros com "Zêta" na primeira página.
   */
  private void conferirBuscaPaginacaoEOrdemInvalida(String caminho, String rotuloPlural)
      throws Exception {
    String pagina1 = html(get(caminho).param("q", "ZETA"));
    assertThat(pagina1)
        .contains(PRIMEIRA_PAGINA)
        .contains("de <span class=\"font-semibold\">30</span> " + rotuloPlural)
        .contains("Busca: ZETA");

    String pagina2 = html(get(caminho).param("q", "zeta").param("pagina", "2"));
    assertThat(pagina2).contains(SEGUNDA_PAGINA).contains("aria-current=\"page\"");

    String semResultado = html(get(caminho).param("q", "nada-parecido-com-isso"));
    assertThat(semResultado).contains("Nenhum resultado com esses filtros.");

    // Ordem fora da lista branca e página inválida: sem erro, cai no padrão.
    String invalida =
        html(
            get(caminho)
                .param("q", "zeta")
                .param("ordem", "-nome;drop table")
                .param("pagina", "abc")
                .param("tamanho", "7"));
    assertThat(invalida).contains(PRIMEIRA_PAGINA);
    assertThat(semAtributosVariaveis(invalida))
        .isEqualTo(semAtributosVariaveis(html(get(caminho).param("q", "zeta"))));
  }

  /** Remove o token CSRF, que muda entre requisições, para comparar duas páginas. */
  private static String semAtributosVariaveis(String html) {
    return html.replaceAll("name=\"_csrf\"[^>]*>", "").replaceAll("<meta name=\"_csrf\"[^>]*>", "");
  }

  private static void antes(String pagina, String primeiro, String segundo) {
    assertThat(pagina.indexOf(primeiro)).as(primeiro).isGreaterThanOrEqualTo(0);
    assertThat(pagina.indexOf(segundo)).as(segundo).isGreaterThan(pagina.indexOf(primeiro));
  }

  @Test
  void fornecedores() throws Exception {
    conferirBuscaPaginacaoEOrdemInvalida("/cadastros/fornecedores", "fornecedores");
    antes(html(get("/cadastros/fornecedores").param("q", "zeta")), "Zêta 01", "Zêta 02");
    antes(
        html(get("/cadastros/fornecedores").param("q", "zeta").param("ordem", "-nome")),
        "Zêta 30",
        "Zêta 29");
    String pf = html(get("/cadastros/fornecedores").param("q", "zeta").param("tipo", "PF"));
    assertThat(pf).contains("15 fornecedores").contains("Tipo: ").doesNotContain("Zêta 02<");
  }

  @Test
  void categorias() throws Exception {
    conferirBuscaPaginacaoEOrdemInvalida("/cadastros/categorias", "categorias");
    antes(
        html(get("/cadastros/categorias").param("q", "zeta").param("ordem", "-nome")),
        "Categoria Zêta 30",
        "Categoria Zêta 29");
    String inativas =
        html(get("/cadastros/categorias").param("q", "zeta").param("situacao", "inativas"));
    assertThat(inativas).contains("5 categorias").contains("Situação: ");
  }

  @Test
  void contratos() throws Exception {
    conferirBuscaPaginacaoEOrdemInvalida("/cadastros/contratos", "contratos");
    antes(
        html(get("/cadastros/contratos").param("q", "zeta").param("ordem", "-valor")),
        "Contrato Zêta 30",
        "Contrato Zêta 29");
    String encerrados =
        html(get("/cadastros/contratos").param("q", "zeta").param("situacao", "ENCERRADO"));
    assertThat(encerrados).contains("10 contratos").contains("Situação: ");
  }

  @Test
  void contas() throws Exception {
    conferirBuscaPaginacaoEOrdemInvalida("/cadastros/contas", "contas");
    antes(
        html(get("/cadastros/contas").param("q", "zeta").param("ordem", "-saldo")),
        "Conta Zêta 30",
        "Conta Zêta 29");
    String carteiras =
        html(get("/cadastros/contas").param("q", "zeta").param("tipo", "CARTEIRA_DIGITAL"));
    assertThat(carteiras).contains("10 contas").contains("Tipo: ");
  }

  @Test
  void usuarios() throws Exception {
    conferirBuscaPaginacaoEOrdemInvalida("/cadastros/usuarios", "usuários");
    antes(
        html(get("/cadastros/usuarios").param("q", "zeta").param("ordem", "-email")),
        "zeta.30@teste.com",
        "zeta.29@teste.com");
    String revisores =
        html(get("/cadastros/usuarios").param("q", "zeta").param("perfil", "REVISOR"));
    assertThat(revisores).contains("15 usuários").contains("Perfil: ");
  }

  @Test
  void entradasComTotaisDoResultadoInteiro() throws Exception {
    conferirBuscaPaginacaoEOrdemInvalida("/entradas", "entradas");
    antes(
        html(get("/entradas").param("q", "zeta").param("ordem", "valor")),
        "Pagante Zêta 01",
        "Pagante Zêta 02");
    // Totais valem para as 30 entradas, não só para as 25 da página: soma de 100 a 3.000 = 46.500;
    // adiantamentos (múltiplos de 3) = 100 x (3+6+...+30) = 16.500.
    String pagina = html(get("/entradas").param("q", "zeta"));
    assertThat(pagina).contains("R$ 46.500,00").contains("R$ 16.500,00").contains("R$ 30.000,00");
    String adiantamentos =
        html(
            get("/entradas")
                .param("q", "zeta")
                .param("origem", "GARANTIDORA_ADIANTAMENTO")
                .param("mes", "2026-10"));
    assertThat(adiantamentos).contains("10 entradas").contains("Origem: ").contains("Mês: 10/2026");
  }

  @Test
  void transferencias() throws Exception {
    conferirBuscaPaginacaoEOrdemInvalida("/transferencias", "transferências");
    antes(
        html(get("/transferencias").param("q", "zeta").param("ordem", "codigo")), "TZ001", "TZ002");
    String conta =
        html(get("/transferencias").param("q", "zeta").param("contaId", String.valueOf(BASE + 3)));
    assertThat(conta).contains("15 transferências").contains("Conta: Conta Zêta 03");
  }

  @Test
  void importacoesDeExtrato() throws Exception {
    conferirBuscaPaginacaoEOrdemInvalida("/extrato", "importações");
    antes(
        html(get("/extrato").param("q", "zeta").param("ordem", "-lancamentos")),
        "extrato-zêta-30.ofx",
        "extrato-zêta-29.ofx");
    String conta =
        html(get("/extrato").param("q", "zeta").param("contaId", String.valueOf(BASE + 2)));
    assertThat(conta).contains("15 importações").contains("Conta: Conta Zêta 02");
  }

  @Test
  void alertas() throws Exception {
    conferirBuscaPaginacaoEOrdemInvalida("/alertas", "alertas");
    antes(html(get("/alertas").param("q", "zeta").param("ordem", "despesa")), "DZ001", "DZ002");
    String a03 = html(get("/alertas").param("q", "zeta").param("regra", "A03"));
    assertThat(a03).contains("15 alertas").contains("Regra: ");
  }

  @Test
  void aPagar() throws Exception {
    usuarioAtual.definir(Usuario.novo("lanc-listas@condominio.com", "Lançador", Perfil.LANCADOR));
    conferirBuscaPaginacaoEOrdemInvalida("/a-pagar", "despesas aguardando pagamento");
    // Padrão: vencimento mais próximo primeiro.
    antes(html(get("/a-pagar").param("q", "zeta")), "DZ001", "DZ002");
    antes(html(get("/a-pagar").param("q", "zeta").param("ordem", "-valor")), "DZ030", "DZ029");
    String vencidas = html(get("/a-pagar").param("q", "zeta").param("vencidas", "true"));
    assertThat(vencidas)
        .contains("15 despesas aguardando pagamento")
        .contains("Vencidas")
        .contains("name=\"voltar\" value=\"/a-pagar?q=zeta&amp;vencidas=true\"");
  }
}
