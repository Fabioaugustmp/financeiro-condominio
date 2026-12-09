package br.com.condominio.financeiro.relatorio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.orcamento.Orcamento;
import br.com.condominio.financeiro.cadastro.orcamento.OrcamentoRepository;
import br.com.condominio.financeiro.carga.ImportadorCarga;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes de integração e web da FIN-063 (Relatório Previsto x realizado), conferindo o aceite sobre
 * os dados migrados de nov/2025 a out/2026 por categoria (excluindo transferências) e restrição de
 * perfis.
 */
@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
class PrevistoRealizadoWebTest extends IntegracaoTest {

  @Autowired MockMvc mvc;
  @Autowired PrevistoRealizadoService service;
  @Autowired List<ImportadorCarga> importadores;
  @Autowired DespesaRepository despesas;
  @Autowired CategoriaRepository categorias;
  @Autowired OrcamentoRepository orcamentos;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired JdbcTemplate jdbc;

  @Test
  @Transactional
  void totalRealizadoDeNov2025AOut2026PorCategoriaConfereComDespesasExcluindoTransferencias()
      throws Exception {
    assumeTrue(
        Files.exists(Path.of("dados", "despesas_migradas.csv")),
        "dados/despesas_migradas.csv não está no disco.");

    jdbc.execute("DELETE FROM alerta");
    jdbc.execute("DELETE FROM comprovante");
    jdbc.execute("DELETE FROM lancamento_extrato");
    jdbc.execute("DELETE FROM aprovacao");
    jdbc.execute("DELETE FROM despesa");
    jdbc.execute("DELETE FROM transferencia_interna");
    jdbc.execute("DELETE FROM contrato");
    jdbc.execute("DELETE FROM orcamento");
    jdbc.execute("DELETE FROM fornecedor");
    jdbc.execute("DELETE FROM categoria");
    jdbc.execute("DELETE FROM alcada");
    jdbc.execute("DELETE FROM conta");

    for (ImportadorCarga imp : importadores) {
      imp.importar();
    }

    Usuario financeiro =
        usuarios.save(Usuario.novo("fin-063@condominio.com", "Financeiro 063", Perfil.FINANCEIRO));
    Usuario sindico =
        usuarios.save(Usuario.novo("sind-063@condominio.com", "Síndico 063", Perfil.SINDICO));
    Usuario revisor =
        usuarios.save(Usuario.novo("rev-063@condominio.com", "Revisor 063", Perfil.REVISOR));
    Usuario lancador =
        usuarios.save(Usuario.novo("lanc-063@condominio.com", "Lançador 063", Perfil.LANCADOR));

    // LANCADOR não acessa relatórios
    usuarioAtual.definir(lancador);
    mvc.perform(get("/relatorios")).andExpect(status().isForbidden());
    mvc.perform(get("/relatorios/previsto-realizado")).andExpect(status().isForbidden());

    // FINANCEIRO, SINDICO e REVISOR têm acesso
    usuarioAtual.definir(financeiro);
    mvc.perform(get("/relatorios"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/relatorios/previsto-realizado"));

    // Cadastra orçamento para uma categoria em 10/2026 para exercitar diferença e percentual
    Categoria agua = categorias.findByNomeIgnoreCase("Água e esgoto").orElseThrow();
    orcamentos.save(Orcamento.novo(2026, agua, 10, new BigDecimal("30000.00")));

    // Soma real das 535 despesas migradas (as 18 transferências já viraram TransferenciaInterna)
    Map<String, BigDecimal> esperadoPorCategoria = new LinkedHashMap<>();
    BigDecimal somaTotalEsperada = BigDecimal.ZERO;
    for (Despesa d : despesas.findAll()) {
      esperadoPorCategoria.merge(d.getCategoria().getNome(), d.getValorLiquido(), BigDecimal::add);
      somaTotalEsperada = somaTotalEsperada.add(d.getValorLiquido());
    }
    assertThat(somaTotalEsperada).isEqualByComparingTo("2274332.07");

    RelatorioPrevistoRealizado relatorio =
        service.gerar(YearMonth.of(2025, 11), YearMonth.of(2026, 10));

    assertThat(relatorio.totalRealizado()).isEqualByComparingTo(somaTotalEsperada);
    assertThat(relatorio.totalPrevisto()).isEqualByComparingTo("30000.00");
    assertThat(relatorio.linhasPorCategoria()).hasSize(esperadoPorCategoria.size());
    for (LinhaPrevistoRealizado linha : relatorio.linhasPorCategoria()) {
      assertThat(linha.realizado())
          .as("categoria %s", linha.categoriaNome())
          .isEqualByComparingTo(esperadoPorCategoria.get(linha.categoriaNome()));
      assertThat(linha.categoriaNome()).isNotEqualToIgnoringCase("Transferência interna");
    }

    // Conferência da renderização web
    mvc.perform(
            get("/relatorios/previsto-realizado")
                .param("inicio", "2025-11")
                .param("fim", "2026-10"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Previsto x realizado")))
        .andExpect(content().string(containsString("R$ 2.274.332,07")))
        .andExpect(content().string(containsString("R$ 30.000,00")))
        .andExpect(content().string(containsString("Água e esgoto")))
        .andExpect(content().string(not(containsString("Transferência interna"))));

    // Período invertido mostra erro amigável
    mvc.perform(
            get("/relatorios/previsto-realizado")
                .param("inicio", "2026-10")
                .param("fim", "2026-09"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("anterior ao mês inicial")));

    // SINDICO e REVISOR acessam normalmente
    usuarioAtual.definir(sindico);
    mvc.perform(
            get("/relatorios/previsto-realizado")
                .param("inicio", "2026-10")
                .param("fim", "2026-10"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("R$ 193.074,81")));

    usuarioAtual.definir(revisor);
    mvc.perform(
            get("/relatorios/previsto-realizado")
                .param("inicio", "2026-10")
                .param("fim", "2026-10"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("R$ 193.074,81")));
  }
}
