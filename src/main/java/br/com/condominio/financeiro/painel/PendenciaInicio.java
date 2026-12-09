package br.com.condominio.financeiro.painel;

/** Cartão de pendência exibido na tela Início conforme o perfil do usuário (FIN-062). */
public record PendenciaInicio(
    String rotulo,
    long quantidade,
    String detalhe,
    String link,
    String textoLink,
    boolean alerta) {}
