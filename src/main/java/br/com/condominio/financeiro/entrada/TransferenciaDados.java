package br.com.condominio.financeiro.entrada;

import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Dados de entrada para registrar uma {@link TransferenciaInterna} (FIN-047). */
public record TransferenciaDados(
    LocalDate data,
    LocalDate competencia,
    Long contaOrigemId,
    Long contaDestinoId,
    BigDecimal valor,
    BigDecimal tarifa,
    String motivo,
    ArquivoEnviado comprovante) {}
