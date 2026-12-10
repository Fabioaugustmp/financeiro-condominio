package br.com.condominio.financeiro.entrada;

import java.math.BigDecimal;
import org.springframework.data.domain.Page;

/**
 * Página de entradas e os totais de todo o resultado filtrado, separando receitas de adiantamentos
 * da garantidora (dívida) como em {@link ResumoEntradas} (FIN-046, FIN-102).
 */
public record ListaEntradas(
    Page<Entrada> pagina,
    BigDecimal totalReceitas,
    BigDecimal totalDividas,
    BigDecimal totalGeral) {}
