package br.com.condominio.financeiro.usuario;

import static br.com.condominio.financeiro.usuario.Perfil.ADMIN;
import static br.com.condominio.financeiro.usuario.Perfil.FINANCEIRO;
import static br.com.condominio.financeiro.usuario.Perfil.LANCADOR;
import static br.com.condominio.financeiro.usuario.Perfil.REVISOR;
import static br.com.condominio.financeiro.usuario.Perfil.SINDICO;

import java.util.Arrays;
import java.util.List;

/**
 * Ações que dependem do perfil, com a matriz da ESPECIFICACAO, seção 1, mais o perfil {@code ADMIN}
 * (gerencia usuários, cadastros, carga e espelho sem aprovar despesas nem assinar fechamento). Esta
 * é a fonte única: os serviços pedem a ação ({@link VerificadorPerfil#exigirAcao}), não uma lista
 * de perfis.
 *
 * <p>Regras que dependem do registro (quem lançou não aprova a própria despesa, por exemplo) ficam
 * nos serviços, não aqui.
 */
public enum Acao {
  VISUALIZAR(Perfil.values()),
  LANCAR_DESPESA(LANCADOR),
  LANCAR_ENTRADA(LANCADOR),
  MARCAR_DESPESA_PAGA(LANCADOR),
  PROPOR_FORNECEDOR(LANCADOR),
  CANCELAR_DESPESA(LANCADOR, FINANCEIRO),
  APROVAR_DESPESA(FINANCEIRO, SINDICO),
  RESPONDER_ALERTA(LANCADOR, FINANCEIRO, SINDICO),
  EDITAR_CADASTROS(FINANCEIRO, ADMIN),
  IMPORTAR_EXTRATO(FINANCEIRO),
  CONCILIAR(FINANCEIRO),
  FECHAR_MES(FINANCEIRO),
  VER_RELATORIOS(FINANCEIRO, SINDICO, REVISOR, ADMIN),
  COMENTAR_DESPESA(REVISOR),
  ASSINAR_FECHAMENTO(REVISOR),
  /** Ninguém edita uma despesa aprovada; só os campos de pagamento mudam (regra B10). */
  EDITAR_DESPESA_APROVADA();

  private final List<Perfil> perfisPermitidos;

  Acao(Perfil... perfisPermitidos) {
    this.perfisPermitidos = Arrays.asList(perfisPermitidos);
  }

  public List<Perfil> perfisPermitidos() {
    return perfisPermitidos;
  }
}
