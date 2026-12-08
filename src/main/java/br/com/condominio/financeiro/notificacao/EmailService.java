package br.com.condominio.financeiro.notificacao;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

/**
 * Infraestrutura de envio de e-mail em texto simples com templates Thymeleaf (FIN-044). Os e-mails
 * são publicados como eventos e enviados apenas em {@code AFTER_COMMIT}, garantindo que nenhuma
 * notificação saia se a transação de negócio sofrer rollback.
 */
@Service
public class EmailService {

  private static final Logger LOG = LoggerFactory.getLogger(EmailService.class);
  private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");

  private final ApplicationEventPublisher publicador;
  private final ObjectProvider<JavaMailSender> mailSenderProvider;
  private final TemplateEngine templateEngine;
  private final EmailProperties props;

  public EmailService(
      ApplicationEventPublisher publicador,
      ObjectProvider<JavaMailSender> mailSenderProvider,
      @Qualifier("templateEngineEmail") TemplateEngine templateEngine,
      EmailProperties props) {
    this.publicador = publicador;
    this.mailSenderProvider = mailSenderProvider;
    this.templateEngine = templateEngine;
    this.props = props;
  }

  /**
   * Agenda o envio de um e-mail para após o commit da transação atual. Destinatários vazios ou
   * repetidos são filtrados.
   */
  public void agendarEnvio(
      List<String> destinatarios, String assunto, String template, Map<String, Object> variaveis) {
    if (destinatarios == null || destinatarios.isEmpty()) {
      return;
    }
    Set<String> limpos = new LinkedHashSet<>();
    for (String d : destinatarios) {
      if (d != null && !d.isBlank()) {
        limpos.add(d.trim());
      }
    }
    if (limpos.isEmpty()) {
      return;
    }
    Map<String, Object> copia = variaveis == null ? Map.of() : Map.copyOf(variaveis);
    publicador.publishEvent(new EnvioEmailEvento(List.copyOf(limpos), assunto, template, copia));
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void enviarAposCommit(EnvioEmailEvento evento) {
    if (!props.isHabilitado()) {
      return;
    }
    JavaMailSender sender = mailSenderProvider.getIfAvailable();
    if (sender == null) {
      LOG.warn("JavaMailSender não configurado; e-mail '{}' não enviado.", evento.assunto());
      return;
    }
    try {
      String corpo = renderizar(evento.template(), evento.variaveis());
      SimpleMailMessage msg = new SimpleMailMessage();
      msg.setFrom(props.getRemetente());
      msg.setTo(evento.destinatarios().toArray(String[]::new));
      msg.setSubject(evento.assunto());
      msg.setText(corpo);
      sender.send(msg);
    } catch (RuntimeException e) {
      LOG.error("Falha ao enviar e-mail '{}': {}", evento.assunto(), e.getMessage());
    }
  }

  public String renderizar(String template, Map<String, Object> variaveis) {
    Context ctx = new Context(PT_BR);
    if (variaveis != null) {
      ctx.setVariables(variaveis);
    }
    return templateEngine.process(template, ctx);
  }
}
