package br.com.condominio.financeiro.espelho;

/** Modo de operação do espelho na planilha Google FinRPP (FIN-081). */
public enum ModoEspelho {
  /** Nenhuma chamada ao Google é feita (padrão). */
  DESLIGADO,
  /** Registra no log e no banco o que gravaria, sem escrever na planilha nem no Drive. */
  SIMULACAO,
  /** Envia eventos e comprovantes para a planilha configurada. */
  ATIVO
}
