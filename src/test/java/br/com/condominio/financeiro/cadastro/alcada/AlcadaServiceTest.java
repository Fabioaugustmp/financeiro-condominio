package br.com.condominio.financeiro.cadastro.alcada;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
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
import org.springframework.transaction.annotation.Transactional;

@Import(UsuarioAtualFixoConfig.class)
@Transactional
class AlcadaServiceTest extends IntegracaoTest {

  @Autowired AlcadaService servico;
  @Autowired UsuarioAtualFixo usuarioAtual;

  @BeforeEach
  void financeiro() {
    usuarioAtual.definir(
        Usuario.novo("fin-alcada@condominio.com", "Financeiro", Perfil.FINANCEIRO));
  }

  @Test
  void mudancaDeAlcadaCriaNovaLinhaEPreservaAAnterior() {
    servico.novaAlcada(
        new BigDecimal("2000"), new BigDecimal("20000"), LocalDate.of(2030, 1, 1), null);

    servico.novaAlcada(
        new BigDecimal("2500"), new BigDecimal("25000"), LocalDate.of(2031, 1, 1), null);

    assertThat(servico.vigente()).isPresent();
    assertThat(servico.vigente().get().getLimiteUmaAprovacao()).isEqualByComparingTo("2500");
    assertThat(servico.historico()).hasSize(2);
    assertThat(servico.historico().get(1).getLimiteUmaAprovacao()).isEqualByComparingTo("2000");
  }

  @Test
  void novaAlcadaNaoPodeComecarAntesDaVigente() {
    servico.novaAlcada(
        new BigDecimal("2000"), new BigDecimal("20000"), LocalDate.of(2032, 6, 1), null);

    assertThatThrownBy(() ->
            servico.novaAlcada(
                new BigDecimal("3000"), new BigDecimal("30000"), LocalDate.of(2032, 1, 1), null))
        .isInstanceOfSatisfying(
            CampoInvalidoException.class, e -> assertThat(e.getCampo()).isEqualTo("vigenteDesde"));
  }

  @Test
  void limiteDeAssembleiaMenorQueOLimiteDeUmaAprovacaoERecusado() {
    assertThatThrownBy(() ->
            servico.novaAlcada(
                new BigDecimal("5000"), new BigDecimal("4000"), LocalDate.of(2033, 1, 1), null))
        .isInstanceOfSatisfying(
            CampoInvalidoException.class,
            e -> assertThat(e.getCampo()).isEqualTo("limiteAssembleia"));
  }

  @Test
  void novaAlcadaComAtaGuardaChaveENomeDoArquivo() {
    ArquivoEnviado pdf =
        new ArquivoEnviado("ata-2035.pdf", "%PDF-1.7 ata".getBytes(StandardCharsets.US_ASCII));

    Alcada criada =
        servico.novaAlcada(
            new BigDecimal("2000"), new BigDecimal("20000"), LocalDate.of(2035, 1, 1), pdf);

    assertThat(criada.getAtaChave()).endsWith(".pdf");
    assertThat(criada.getAtaNome()).isEqualTo("ata-2035.pdf");
  }

  @Test
  void sindicoNaoAlteraAlcada() {
    usuarioAtual.definir(Usuario.novo("sind-alcada@condominio.com", "Síndico", Perfil.SINDICO));

    assertThatThrownBy(() ->
            servico.novaAlcada(
                new BigDecimal("2000"), new BigDecimal("20000"), LocalDate.of(2034, 1, 1), null))
        .isInstanceOf(AcessoNegadoException.class);
  }
}
