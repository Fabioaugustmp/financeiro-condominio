package br.com.condominio.financeiro.cadastro.contrato;

import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Dados de um contrato vindos do formulário. {@code pdf} é opcional na edição. */
public record ContratoDados(
    Long fornecedorId,
    Long categoriaId,
    String objeto,
    BigDecimal valorMensalReferencia,
    Integer parcelasTotais,
    LocalDate inicio,
    LocalDate fim,
    String indiceReajuste,
    LocalDate dataBaseReajuste,
    boolean pagamentoEmPartes,
    SituacaoContrato situacao,
    ArquivoEnviado pdf) {}
