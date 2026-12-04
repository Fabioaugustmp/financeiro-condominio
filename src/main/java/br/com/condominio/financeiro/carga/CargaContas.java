package br.com.condominio.financeiro.carga;

import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaDados;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.cadastro.conta.TipoConta;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cria as 3 contas iniciais descritas na ESPECIFICACAO (seção 2): Sicoob conta corrente, aplicação
 * do fundo de reserva (RDC Sicoob) e conta Mercado Pago do condomínio. Chave natural: nome.
 */
@Component
@Order(5)
class CargaContas implements ImportadorCarga {

  private static final LocalDate DATA_SALDO_INICIAL = LocalDate.of(2025, 11, 1);

  private static final List<ContaDados> CONTAS_INICIAIS =
      List.of(
          new ContaDados(
              "Sicoob conta corrente",
              "Sicoob",
              null,
              null,
              TipoConta.CORRENTE,
              BigDecimal.ZERO,
              DATA_SALDO_INICIAL),
          new ContaDados(
              "Aplicação do fundo de reserva (RDC Sicoob)",
              "Sicoob",
              null,
              null,
              TipoConta.APLICACAO_FUNDO_RESERVA,
              BigDecimal.ZERO,
              DATA_SALDO_INICIAL),
          new ContaDados(
              "Conta Mercado Pago do condomínio",
              "Mercado Pago",
              null,
              null,
              TipoConta.CARTEIRA_DIGITAL,
              BigDecimal.ZERO,
              DATA_SALDO_INICIAL));

  private final ContaRepository contas;

  CargaContas(ContaRepository contas) {
    this.contas = contas;
  }

  @Override
  public String nome() {
    return "contas";
  }

  @Override
  @Transactional
  public ResumoImportacao importar() {
    int criados = 0;
    int ignorados = 0;
    for (ContaDados dados : CONTAS_INICIAIS) {
      if (contas.existsByNomeIgnoreCase(dados.nome())) {
        ignorados++;
        continue;
      }
      contas.save(Conta.nova(dados));
      criados++;
    }
    return new ResumoImportacao(criados, ignorados, List.of());
  }
}
