package br.com.condominio.financeiro.carga;

import br.com.condominio.financeiro.alerta.AlertaRepository;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.despesa.Comprovante;
import br.com.condominio.financeiro.despesa.ComprovanteRepository;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.entrada.TransferenciaDados;
import br.com.condominio.financeiro.entrada.TransferenciaInterna;
import br.com.condominio.financeiro.entrada.TransferenciaInternaRepository;
import br.com.condominio.financeiro.entrada.TransferenciaInternaService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Converte as 18 linhas migradas da categoria "Transferência interna" em {@link
 * TransferenciaInterna} (Sicoob conta corrente → Conta Mercado Pago do condomínio), removendo-as da
 * tabela de despesas e movendo seus comprovantes (FIN-048). Idempotente por {@code
 * origem_migracao_codigo}.
 */
@Component
@Order(7)
class CargaTransferenciasMigradas implements ImportadorCarga {

  private static final String CONTA_ORIGEM = "Sicoob conta corrente";
  private static final String CONTA_DESTINO = "Conta Mercado Pago do condomínio";

  private final DespesaRepository despesas;
  private final ComprovanteRepository comprovantes;
  private final AlertaRepository alertas;
  private final ContaRepository contas;
  private final TransferenciaInternaRepository transferencias;

  CargaTransferenciasMigradas(
      DespesaRepository despesas,
      ComprovanteRepository comprovantes,
      AlertaRepository alertas,
      ContaRepository contas,
      TransferenciaInternaRepository transferencias) {
    this.despesas = despesas;
    this.comprovantes = comprovantes;
    this.alertas = alertas;
    this.contas = contas;
    this.transferencias = transferencias;
  }

  @Override
  public String nome() {
    return "transferencias_migradas";
  }

  @Override
  @Transactional
  public ResumoImportacao importar() {
    List<Despesa> marcadas = despesas.findByTransferenciaMigradaTrueOrderByCodigoAsc();
    if (marcadas.isEmpty()) {
      return new ResumoImportacao(0, (int) transferencias.count(), List.of());
    }

    Conta origem = contas.findByNomeIgnoreCase(CONTA_ORIGEM).orElse(null);
    Conta destino = contas.findByNomeIgnoreCase(CONTA_DESTINO).orElse(null);
    if (origem == null || destino == null) {
      return new ResumoImportacao(
          0,
          0,
          List.of(
              "Contas iniciais '"
                  + CONTA_ORIGEM
                  + "' e '"
                  + CONTA_DESTINO
                  + "' são necessárias para converter transferências migradas."));
    }

    int criados = 0;
    int ignorados = 0;
    for (Despesa despesa : marcadas) {
      List<Comprovante> anexos = comprovantes.findByDespesaIdOrderByIdAsc(despesa.getId());
      if (transferencias.existsByOrigemMigracaoCodigo(despesa.getCodigo())) {
        comprovantes.deleteAll(anexos);
        alertas.deleteByDespesaId(despesa.getId());
        despesas.delete(despesa);
        ignorados++;
        continue;
      }

      LocalDate data =
          despesa.getDataPagamento() != null
              ? despesa.getDataPagamento()
              : despesa.getCompetencia();
      String codigo =
          TransferenciaInternaService.formatarCodigo(transferencias.proximoNumeroCodigo());
      TransferenciaInterna criada =
          transferencias.save(
              TransferenciaInterna.nova(
                  codigo,
                  origem,
                  destino,
                  null,
                  new TransferenciaDados(
                      data,
                      despesa.getCompetencia(),
                      origem.getId(),
                      destino.getId(),
                      despesa.getValorLiquido(),
                      BigDecimal.ZERO,
                      despesa.getDescricao(),
                      null),
                  despesa.getCodigo()));

      for (Comprovante anexo : anexos) {
        anexo.moverParaTransferencia(criada);
      }
      alertas.deleteByDespesaId(despesa.getId());
      despesas.delete(despesa);
      criados++;
    }
    return new ResumoImportacao(criados, ignorados, List.of());
  }
}
