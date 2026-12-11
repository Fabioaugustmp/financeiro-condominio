package br.com.condominio.financeiro.entrada;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.data.jpa.domain.Specification;

/** Implementação de {@link EntradaTotais} com Criteria: {@code SUM(valor) GROUP BY origem}. */
class EntradaTotaisImpl implements EntradaTotais {

  @PersistenceContext private EntityManager em;

  @Override
  public Map<OrigemEntrada, BigDecimal> somarPorOrigem(Specification<Entrada> filtro) {
    CriteriaBuilder cb = em.getCriteriaBuilder();
    CriteriaQuery<Tuple> consulta = cb.createTupleQuery();
    Root<Entrada> raiz = consulta.from(Entrada.class);
    Predicate onde = filtro.toPredicate(raiz, consulta, cb);
    consulta.multiselect(raiz.get("origem"), cb.sum(raiz.<BigDecimal>get("valor")));
    if (onde != null) {
      consulta.where(onde);
    }
    consulta.groupBy(raiz.get("origem"));
    Map<OrigemEntrada, BigDecimal> somas = new EnumMap<>(OrigemEntrada.class);
    for (Tuple linha : em.createQuery(consulta).getResultList()) {
      somas.put(linha.get(0, OrigemEntrada.class), linha.get(1, BigDecimal.class));
    }
    return somas;
  }
}
