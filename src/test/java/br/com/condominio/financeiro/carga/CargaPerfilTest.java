package br.com.condominio.financeiro.carga;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.condominio.financeiro.FinanceiroApplication;
import br.com.condominio.financeiro.IntegracaoTest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.ExitCodeEvent;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ApplicationListener;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.web.context.WebApplicationContext;

/**
 * Testa o perfil {@code carga} de ponta a ponta (FIN-020): sobe a aplicação sem servidor web, roda
 * os importadores em ordem, encerra o contexto e devolve código 0 (sem erros) ou 1 (com erros).
 */
class CargaPerfilTest {

  @Test
  void perfilCargaRodaImportadoresSemServidorWebEEncerraComCodigoZero(@TempDir Path pasta)
      throws Exception {
    escreverCsvs(pasta, false);
    String schema = "carga_perfil_ok";
    recriarSchema(schema);
    try {
      // Spring Boot só publica ExitCodeEvent quando o código é diferente de 0.
      AtomicInteger codigoEvento = new AtomicInteger(0);
      ConfigurableApplicationContext contexto = rodarPerfilCarga(pasta, schema, codigoEvento);

      assertThat(contexto).isNotInstanceOf(WebApplicationContext.class);
      assertThat(contexto.isActive()).isFalse();
      assertThat(codigoEvento.get()).isZero();

      assertThat(contar(schema, "categoria")).isEqualTo(1);
      assertThat(contar(schema, "fornecedor")).isEqualTo(1);
      assertThat(contar(schema, "contrato")).isEqualTo(1);
      assertThat(contar(schema, "alcada")).isEqualTo(1);
      assertThat(contar(schema, "conta")).isEqualTo(3);
    } finally {
      apagarSchema(schema);
    }
  }

  @Test
  void perfilCargaRetornaCodigoUmQuandoHaErroEmLinha(@TempDir Path pasta) throws Exception {
    escreverCsvs(pasta, true);
    String schema = "carga_perfil_erro";
    recriarSchema(schema);
    try {
      AtomicInteger codigoSaida = new AtomicInteger(-1);
      ConfigurableApplicationContext contexto = rodarPerfilCarga(pasta, schema, codigoSaida);

      assertThat(contexto.isActive()).isFalse();
      assertThat(codigoSaida.get()).isEqualTo(1);
    } finally {
      apagarSchema(schema);
    }
  }

  private static ConfigurableApplicationContext rodarPerfilCarga(
      Path pasta, String schema, AtomicInteger codigoSaida) {
    var postgres = IntegracaoTest.postgres();
    String url =
        postgres.getJdbcUrl()
            + (postgres.getJdbcUrl().contains("?") ? "&" : "?")
            + "currentSchema="
            + schema;
    return new SpringApplicationBuilder(FinanceiroApplication.class)
        .profiles("carga")
        .listeners((ApplicationListener<ExitCodeEvent>) e -> codigoSaida.set(e.getExitCode()))
        .properties(
            "spring.datasource.url=" + url,
            "spring.datasource.username=" + postgres.getUsername(),
            "spring.datasource.password=" + postgres.getPassword(),
            "spring.flyway.schemas=" + schema,
            "spring.jpa.properties.hibernate.default_schema=" + schema,
            "carga.pasta=" + pasta)
        .run();
  }

  private static void escreverCsvs(Path pasta, boolean comErro) throws IOException {
    String linhaExtraCategoria = comErro ? "\nInvalida,GrupoDesconhecido,Não" : "";
    Files.writeString(
        pasta.resolve("categorias.csv"),
        "Categoria,Grupo,Pode usar fundo de reserva\nEnergia elétrica,Ordinária,Não"
            + linhaExtraCategoria
            + "\n",
        StandardCharsets.UTF_8);

    Files.writeString(
        pasta.resolve("fornecedores.csv"),
        """
        ID,Nome padronizado,CNPJ/CPF,Tipo,Categoria padrão,Grafias encontradas na planilha anterior,Ativo
        F1,Equatorial Goiás,97.458.533/0001-53,PJ,Energia elétrica,EQUATORIAL,Sim
        """,
        StandardCharsets.UTF_8);

    Files.writeString(
        pasta.resolve("contratos.csv"),
        """
        ID,Fornecedor,Objeto,Categoria,Valor mensal de referência (R$),Parcelas totais,Última parcela paga,Início,Reajuste observado,Situação
        C1,Equatorial Goiás,Fornecimento mensal,Energia elétrica,1000.00,,,,Sem reajuste,Vigente
        """,
        StandardCharsets.UTF_8);

    Files.writeString(
        pasta.resolve("alcadas.csv"),
        """
        Regra,Valor (R$),Observação
        Até este valor: 1 aprovação (responsável financeiro),2000,Dentro do orçamento
        Acima deste valor: aprovação em assembleia,20000,Obras e uso do fundo
        """,
        StandardCharsets.UTF_8);
  }

  private static void recriarSchema(String schema) throws Exception {
    try (Connection con = conexao();
        Statement st = con.createStatement()) {
      st.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
      st.execute("CREATE SCHEMA " + schema);
    }
  }

  private static void apagarSchema(String schema) throws Exception {
    try (Connection con = conexao();
        Statement st = con.createStatement()) {
      st.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
    }
  }

  private static int contar(String schema, String tabela) throws Exception {
    try (Connection con = conexao();
        Statement st = con.createStatement();
        ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + schema + "." + tabela)) {
      rs.next();
      return rs.getInt(1);
    }
  }

  private static Connection conexao() throws Exception {
    var postgres = IntegracaoTest.postgres();
    return DriverManager.getConnection(
        postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
  }
}
