package br.com.condominio.financeiro.despesa.regras;

import br.com.condominio.financeiro.cadastro.contrato.Contrato;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import java.util.ArrayList;
import java.util.List;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Regra B06: se o contrato informar total de parcelas, {@code total_parcelas} da despesa deve ser
 * igual ao do contrato e o número da parcela não pode repetir outra despesa ativa do mesmo contrato
 * (contratos marcados com {@code pagamentoEmPartes} permitem mais de um boleto da mesma parcela na
 * mesma competência, como o financiamento da cobertura das vagas).
 */
@Component
@Order(6)
public class RegraB06SerieParcelasContrato implements RegraBloqueio {

  private static final List<StatusDespesa> STATUS_IGNORADOS =
      List.of(StatusDespesa.CANCELADA, StatusDespesa.RECUSADA);

  private final DespesaRepository despesas;

  public RegraB06SerieParcelasContrato(DespesaRepository despesas) {
    this.despesas = despesas;
  }

  @Override
  public String codigo() {
    return "B06";
  }

  @Override
  public List<ViolacaoRegra> avaliar(ContextoDespesa contexto) {
    Contrato contrato = contexto.contrato();
    if (contrato == null || contrato.getParcelasTotais() == null) {
      return List.of();
    }
    int totalContrato = contrato.getParcelasTotais();
    List<ViolacaoRegra> violacoes = new ArrayList<>();

    if (contexto.totalParcelas() != totalContrato) {
      violacoes.add(
          new ViolacaoRegra(
              codigo(),
              "totalParcelas",
              "Este contrato tem "
                  + totalContrato
                  + " parcelas. Ajuste o total de parcelas para "
                  + totalContrato
                  + "."));
    }

    if (contrato.getId() != null
        && contexto.parcela() >= 1
        && parcelaRepetida(contexto, contrato)) {
      violacoes.add(
          new ViolacaoRegra(
              codigo(),
              "parcela",
              "A parcela "
                  + contexto.parcela()
                  + " de "
                  + totalContrato
                  + " já foi lançada neste contrato. Confira o número da parcela antes de salvar."));
    }
    return violacoes;
  }

  private boolean parcelaRepetida(ContextoDespesa contexto, Contrato contrato) {
    Long contratoId = contrato.getId();
    int parcela = contexto.parcela();
    if (contrato.isPagamentoEmPartes() && contexto.competencia() != null) {
      return contexto.despesaId() == null
          ? despesas.existsByContratoIdAndParcelaAndCompetenciaNotAndStatusNotIn(
              contratoId, parcela, contexto.competencia(), STATUS_IGNORADOS)
          : despesas.existsByContratoIdAndParcelaAndCompetenciaNotAndStatusNotInAndIdNot(
              contratoId, parcela, contexto.competencia(), STATUS_IGNORADOS, contexto.despesaId());
    }
    return contexto.despesaId() == null
        ? despesas.existsByContratoIdAndParcelaAndStatusNotIn(contratoId, parcela, STATUS_IGNORADOS)
        : despesas.existsByContratoIdAndParcelaAndStatusNotInAndIdNot(
            contratoId, parcela, STATUS_IGNORADOS, contexto.despesaId());
  }
}
