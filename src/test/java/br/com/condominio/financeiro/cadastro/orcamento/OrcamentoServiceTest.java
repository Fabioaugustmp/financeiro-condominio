package br.com.condominio.financeiro.cadastro.orcamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaDados;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaService;
import br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria;
import br.com.condominio.financeiro.comum.AcessoNegadoException;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

@Import(UsuarioAtualFixoConfig.class)
@Transactional
class OrcamentoServiceTest extends IntegracaoTest {

  @Autowired OrcamentoService servico;
  @Autowired CategoriaService categorias;
  @Autowired UsuarioAtualFixo usuarioAtual;

  private Long categoriaId;

  @BeforeEach
  void financeiroComCategoria() {
    usuarioAtual.definir(Usuario.novo("fin-orc@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    categoriaId =
        categorias
            .criar(new CategoriaDados("Orcamento Teste", GrupoCategoria.ORDINARIA, false, true))
            .getId();
  }

  @Test
  void criarMesJaExistenteRecusaComErroAmigavel() {
    servico.criar(2027, categoriaId, 3, new BigDecimal("900"));

    assertThatThrownBy(() -> servico.criar(2027, categoriaId, 3, new BigDecimal("950")))
        .isInstanceOfSatisfying(
            CampoInvalidoException.class,
            e ->
                assertThat(e.getMessage())
                    .contains("Já existe orçamento para esta categoria neste mês"));
  }

  @Test
  void grade_criaEAtualizaMesesSemApagarNem_mesVazio() {
    servico.criar(2027, categoriaId, 1, new BigDecimal("100.00"));
    java.util.HashMap<Integer, BigDecimal> valores = new java.util.HashMap<>();
    valores.put(1, new BigDecimal("150.00"));
    valores.put(2, new BigDecimal("200.00"));
    valores.put(3, null);

    servico.salvarGrade(2027, categoriaId, valores);

    Map<Integer, BigDecimal> lidos = servico.valoresDoAno(2027, categoriaId);
    assertThat(lidos.get(1)).isEqualByComparingTo("150.00");
    assertThat(lidos.get(2)).isEqualByComparingTo("200.00");
    assertThat(lidos).doesNotContainKey(3);
  }

  @Test
  void valorNegativoNaGradeERecusado() {
    assertThatThrownBy(
            () -> servico.salvarGrade(2027, categoriaId, Map.of(4, new BigDecimal("-1"))))
        .isInstanceOfSatisfying(
            CampoInvalidoException.class, e -> assertThat(e.getCampo()).isEqualTo("valor"));
  }

  @Test
  void ataDoAnoSubstituiAAnteriorSemDuplicarALinha() {
    ArquivoEnviado ata1 =
        new ArquivoEnviado("ata1.pdf", "%PDF-1.4 ata primeira".getBytes(StandardCharsets.US_ASCII));
    ArquivoEnviado ata2 =
        new ArquivoEnviado("ata2.pdf", "%PDF-1.4 ata segunda".getBytes(StandardCharsets.US_ASCII));

    servico.anexarAta(2029, ata1);
    servico.anexarAta(2029, ata2);

    assertThat(servico.ata(2029)).isPresent();
    assertThat(servico.ata(2029).get().getArquivoNome()).isEqualTo("ata2.pdf");
  }

  @Test
  void lancadorNaoEditaOrcamento() {
    usuarioAtual.definir(Usuario.novo("lanc-orc@condominio.com", "Lançador", Perfil.LANCADOR));

    assertThatThrownBy(() -> servico.criar(2027, categoriaId, 5, BigDecimal.TEN))
        .isInstanceOf(AcessoNegadoException.class);
  }
}
