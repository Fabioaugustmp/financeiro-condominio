package br.com.condominio.financeiro.notificacao;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.io.InputStream;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * {@link JavaMailSender} em memória ativo apenas no perfil {@code test} (ARQUITETURA, seção 8).
 * Evita conexão SMTP real durante os testes e permite conferir destinatários, assunto e corpo.
 */
@Component
@Primary
@Profile("test")
public class JavaMailSenderFalso implements JavaMailSender {

  private final List<SimpleMailMessage> enviados = new CopyOnWriteArrayList<>();

  public List<SimpleMailMessage> enviados() {
    return List.copyOf(enviados);
  }

  public void limpar() {
    enviados.clear();
  }

  @Override
  public void send(SimpleMailMessage simpleMessage) throws MailException {
    enviados.add(simpleMessage);
  }

  @Override
  public void send(SimpleMailMessage... simpleMessages) throws MailException {
    for (SimpleMailMessage m : simpleMessages) {
      enviados.add(m);
    }
  }

  @Override
  public MimeMessage createMimeMessage() {
    return new MimeMessage(Session.getInstance(new Properties()));
  }

  @Override
  public MimeMessage createMimeMessage(InputStream contentStream) throws MailException {
    return createMimeMessage();
  }

  @Override
  public void send(MimeMessage mimeMessage) throws MailException {
    // Sistema usa apenas SimpleMailMessage (texto simples).
  }

  @Override
  public void send(MimeMessage... mimeMessages) throws MailException {
    // Sistema usa apenas SimpleMailMessage (texto simples).
  }
}
