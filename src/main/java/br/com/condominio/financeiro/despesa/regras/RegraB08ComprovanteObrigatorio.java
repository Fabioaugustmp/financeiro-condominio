package br.com.condominio.financeiro.despesa.regras;

import br.com.condominio.financeiro.despesa.StatusDespesa;
import br.com.condominio.financeiro.despesa.TipoComprovante;
import java.util.List;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Regra B08: pelo menos um comprovante do tipo {@code NF} ou {@code BOLETO} é obrigatório para
 * salvar como {@code LANCADA}. Exceção: tarifa bancária gerada a partir do extrato já conciliado
 * ({@code geradaPeloExtrato == true}).
 */
@Component
@Order(8)
public class RegraB08ComprovanteObrigatorio implements RegraBloqueio {

  @Override
  public String codigo() {
    return "B08";
  }

  @Override
  public List<ViolacaoRegra> avaliar(ContextoDespesa contexto) {
    if (contexto.statusAlvo() != StatusDespesa.LANCADA || contexto.geradaPeloExtrato()) {
      return List.of();
    }
    boolean temNfOuBoleto =
        contexto.tiposComprovante().contains(TipoComprovante.NF)
            || contexto.tiposComprovante().contains(TipoComprovante.BOLETO);
    if (temNfOuBoleto) {
      return List.of();
    }
    return List.of(
        new ViolacaoRegra(
            codigo(),
            "comprovantes",
            "Anexe pelo menos uma nota fiscal (NF) ou boleto antes de enviar a despesa para aprovação."));
  }
}
