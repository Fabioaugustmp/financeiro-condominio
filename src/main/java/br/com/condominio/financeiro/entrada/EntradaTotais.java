package br.com.condominio.financeiro.entrada;

import java.math.BigDecimal;
import java.util.Map;
import org.springframework.data.jpa.domain.Specification;

/**
 * Soma das entradas por origem, calculada no banco com os mesmos filtros da lista (FIN-102). Os
 * totais do topo da tela valem para todo o resultado, não só para a página mostrada.
 */
public interface EntradaTotais {

  Map<OrigemEntrada, BigDecimal> somarPorOrigem(Specification<Entrada> filtro);
}
