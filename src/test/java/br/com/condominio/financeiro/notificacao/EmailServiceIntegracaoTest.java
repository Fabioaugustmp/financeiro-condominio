package br.com.condominio.financeiro.notificacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.condominio.financeiro.IntegracaoTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Testes da FIN-044: {@link EmailService} renderiza templates Thymeleaf em texto simples e envia
 * somente após o commit da transação ({@code AFTER_COMMIT}).
 */
class EmailServiceIntegracaoTest extends IntegracaoTest {

  @Autowired EmailService emailService;
  @Autowired JavaMailSenderFalso mailSender;
  @Autowired PlatformTransactionManager txManager;

  @BeforeEach
  void limparEmails() {
    mailSender.limpar();
  }

  @Test
  void enviaEmailApenasQuandoTransacaoConfirmaENaoEnviaEmRollback() {
    TransactionTemplate tx = new TransactionTemplate(txManager);

    // 1) Rollback: agenda dentro da transação e falha -> nenhum e-mail pode sair.
    assertThatThrownBy(() ->
            tx.executeWithoutResult(status -> {
              emailService.agendarEnvio(
                  List.of("financeiro@condominio.com"),
                  "Teste rollback",
                  "teste-notificacao",
                  Map.of("nome", "Maria", "mensagem", "Não deve ser enviado."));
              assertThat(mailSender.enviados()).isEmpty();
              throw new IllegalStateException("erro simulado");
            }))
        .isInstanceOf(IllegalStateException.class);
    assertThat(mailSender.enviados()).isEmpty();

    // 2) Commit: e-mail é enviado somente depois da confirmação, com template renderizado.
    tx.executeWithoutResult(status -> {
      emailService.agendarEnvio(
          List.of("financeiro@condominio.com", "financeiro@condominio.com", "  "),
          "Teste commit",
          "teste-notificacao",
          Map.of("nome", "Maria", "mensagem", "Pagamento confirmado."));
      // Ainda dentro da transação, nada saiu.
      assertThat(mailSender.enviados()).isEmpty();
    });

    assertThat(mailSender.enviados()).hasSize(1);
    SimpleMailMessage enviado = mailSender.enviados().get(0);
    assertThat(enviado.getFrom()).isEqualTo("financeiro@condominio.local");
    assertThat(enviado.getTo()).containsExactly("financeiro@condominio.com");
    assertThat(enviado.getSubject()).isEqualTo("Teste commit");
    assertThat(enviado.getText())
        .contains("Olá, Maria.")
        .contains("Pagamento confirmado.")
        .contains("Sistema Financeiro do Condomínio");
  }

  @Test
  void ignoraQuandoNaoHaDestinatariosValidos() {
    TransactionTemplate tx = new TransactionTemplate(txManager);
    tx.executeWithoutResult(status ->
        emailService.agendarEnvio(
            List.of("", "   "), "Sem destino", "teste-notificacao", Map.of()));
    assertThat(mailSender.enviados()).isEmpty();
  }
}
