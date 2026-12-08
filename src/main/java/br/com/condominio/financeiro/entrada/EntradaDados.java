package br.com.condominio.financeiro.entrada;

import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Dados de entrada para lançamento ou alteração de uma {@link Entrada} (FIN-046). */
public record EntradaDados(
    LocalDate data,
    Long contaId,
    String pagante,
    FormaRecebimento formaRecebimento,
    OrigemEntrada origem,
    String descricao,
    BigDecimal valor,
    LocalDate competencia,
    ArquivoEnviado comprovante) {}
