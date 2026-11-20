package br.com.condominio.financeiro.cadastro.conta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.comum.AcessoNegadoException;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

@Import(UsuarioAtualFixoConfig.class)
class ContaServiceTest extends IntegracaoTest {

  @Autowired ContaService servico;
  @Autowired UsuarioAtualFixo usuarioAtual;

  @BeforeEach
  void financeiro() {
    usuarioAtual.definir(Usuario.novo("fin-conta@condominio.com", "Financeiro", Perfil.FINANCEIRO));
  }

  private static ContaDados dados(String nome, String saldo) {
    return new ContaDados(
        nome,
        "Sicoob",
        "3001",
        "12345-6",
        TipoConta.CORRENTE,
        new BigDecimal(saldo),
        LocalDate.of(2025, 11, 1));
  }

  @Test
  void financeiroCriaELeAConta() {
    Conta criada = servico.criar(dados("Sicoob Teste Conta", "1500.5"));

    assertThat(servico.listar()).extracting(Conta::getNome).contains("Sicoob Teste Conta");
    assertThat(criada.getSaldoInicial()).isEqualByComparingTo("1500.50");
  }

  @Test
  void financeiroEditaAConta() {
    Conta conta = servico.criar(dados("Mercado Pago Teste", "0"));

    Conta editada = servico.alterar(conta.getId(), dados("Mercado Pago Teste", "250.00"));

    assertThat(editada.getSaldoInicial()).isEqualByComparingTo("250.00");
    assertThat(editada.getAgencia()).isEqualTo("3001");
  }

  @Test
  void nomeDuplicadoIgnorandoMaiusculasEhRecusado() {
    servico.criar(dados("Fundo Reserva Teste", "0"));

    assertThatThrownBy(() -> servico.criar(dados("FUNDO RESERVA TESTE", "0")))
        .isInstanceOfSatisfying(
            CampoInvalidoException.class, e -> assertThat(e.getCampo()).isEqualTo("nome"));
  }

  @Test
  void lancadorLeMasNaoEdita() {
    servico.criar(dados("Carteira Teste Lanc", "0"));
    usuarioAtual.definir(Usuario.novo("lanc-conta@condominio.com", "Lançador", Perfil.LANCADOR));

    assertThat(servico.listar()).isNotEmpty();
    assertThatThrownBy(() -> servico.criar(dados("Outra Conta Lanc", "0")))
        .isInstanceOf(AcessoNegadoException.class);
  }
}
