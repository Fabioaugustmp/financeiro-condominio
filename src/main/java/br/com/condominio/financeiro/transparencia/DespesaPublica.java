package br.com.condominio.financeiro.transparencia;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Despesa exibida no painel público (FIN-067). Fornecedores do tipo MORADOR aparecem sempre como
 * "Reembolso a morador"; sem CPF, dados bancários ou achados de migração.
 */
public record DespesaPublica(
    LocalDate data,
    String fornecedorNome,
    String categoriaNome,
    BigDecimal valor,
    List<ComprovantePublico> comprovantes) {}
