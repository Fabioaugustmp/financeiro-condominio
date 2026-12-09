package br.com.condominio.financeiro.despesa.regras;

import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.TipoComprovante;
import java.util.List;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Regra B07: {@code origem_recurso = FUNDO_RESERVA} só é permitida se a categoria autorizar uso do
 * fundo de reserva ou se houver um comprovante do tipo {@code ATA} anexado (ESPECIFICACAO, seção
 * 3).
 */
@Component
@Order(7)
public class RegraB07FundoReserva implements RegraBloqueio {

  @Override
  public String codigo() {
    return "B07";
  }

  @Override
  public List<ViolacaoRegra> avaliar(ContextoDespesa contexto) {
    if (contexto.origemRecurso() != OrigemRecurso.FUNDO_RESERVA
        || (contexto.anterior() != null && contexto.anterior().isEstorno())) {
      return List.of();
    }
    if (contexto.categoria() != null && contexto.categoria().isPermiteFundoReserva()) {
      return List.of();
    }
    if (contexto.tiposComprovante().contains(TipoComprovante.ATA)) {
      return List.of();
    }
    String nomeCategoria =
        contexto.categoria() == null ? "esta categoria" : contexto.categoria().getNome();
    return List.of(
        new ViolacaoRegra(
            codigo(),
            "origemRecurso",
            "A categoria \""
                + nomeCategoria
                + "\" não permite uso do fundo de reserva. Anexe a ata de aprovação ou troque a origem do recurso."));
  }
}
