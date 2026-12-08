package br.com.condominio.financeiro.notificacao;

import java.util.List;
import java.util.Map;

/** Evento interno publicado dentro da transação e despachado por e-mail após o commit (FIN-044). */
public record EnvioEmailEvento(
    List<String> destinatarios, String assunto, String template, Map<String, Object> variaveis) {}
