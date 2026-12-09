package br.com.condominio.financeiro.painel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.condominio.financeiro.alerta.AlertaRepository;
import br.com.condominio.financeiro.aprovacao.AprovacaoService;
import br.com.condominio.financeiro.aprovacao.FiltroFilaAprovacao;
import br.com.condominio.financeiro.aprovacao.ItemFilaAprovacao;
import br.com.condominio.financeiro.cadastro.alcada.Alcada;
import br.com.condominio.financeiro.cadastro.alcada.AlcadaRepository;
import br.com.condominio.financeiro.cadastro.contrato.Contrato;
import br.com.condominio.financeiro.cadastro.contrato.ContratoRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.orcamento.OrcamentoRepository;
import br.com.condominio.financeiro.comum.Formatadores;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import br.com.condominio.financeiro.despesa.TotalPorCategoria;
import br.com.condominio.financeiro.espelho.EspelhoPainelService;
import br.com.condominio.financeiro.extrato.LancamentoExtratoRepository;
import br.com.condominio.financeiro.extrato.StatusConciliacao;
import br.com.condominio.financeiro.fechamento.FechamentoRepository;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Testes unitários do {@link InicioService} cobrindo perfis, comparações e projeções. */
@ExtendWith(MockitoExtension.class)
class InicioServiceTest {

  private static final Clock CLOCK_FIXO =
      Clock.fixed(Instant.parse("2026-11-16T12:00:00Z"), ZoneId.of("America/Sao_Paulo"));

  @Mock DespesaRepository despesas;
  @Mock OrcamentoRepository orcamentos;
  @Mock ContratoRepository contratos;
  @Mock AlertaRepository alertas;
  @Mock LancamentoExtratoRepository extrato;
  @Mock FechamentoRepository fechamentos;
  @Mock AlcadaRepository alcadas;
  @Mock AprovacaoService aprovacaoService;
  @Mock EspelhoPainelService espelhoService;

  private UsuarioAtualFixo usuarioAtual;
  private InicioService service;

  @BeforeEach
  void setUp() {
    usuarioAtual = new UsuarioAtualFixo();
    usuarioAtual.definir(Usuario.novo("fin@cond.com", "Financeiro", Perfil.FINANCEIRO));
    VerificadorPerfil verificador = new VerificadorPerfil(usuarioAtual);
    service =
        new InicioService(
            despesas,
            orcamentos,
            contratos,
            alertas,
            extrato,
            fechamentos,
            alcadas,
            aprovacaoService,
            espelhoService,
            usuarioAtual,
            verificador,
            new Formatadores(),
            CLOCK_FIXO);
  }

  @Test
  void montaIndicadoresComparacoesCategoriasEPendenciasParaFinanceiro() {
    YearMonth out2026 = YearMonth.of(2026, 10);
    when(despesas.somarValorLiquidoPagoNoPeriodo(
            LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)))
        .thenReturn(new BigDecimal("193074.81"));
    when(despesas.somarValorLiquidoPagoNoPeriodo(
            LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 30)))
        .thenReturn(new BigDecimal("189873.69"));
    when(orcamentos.somarPrevistoPorAnoEMes(2026, 10)).thenReturn(new BigDecimal("190000.00"));
    when(despesas.somarValorLiquidoPagoPorOrigemNoPeriodo(
            OrigemRecurso.FUNDO_RESERVA, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)))
        .thenReturn(new BigDecimal("8569.55"));
    when(despesas.somarValorLiquidoPagoPorOrigemNoPeriodo(
            OrigemRecurso.FUNDO_RESERVA, LocalDate.of(2025, 11, 1), LocalDate.of(2026, 10, 31)))
        .thenReturn(new BigDecimal("153839.01"));

    when(alcadas.findFirstByOrderByVigenteDesdeDesc()).thenReturn(Optional.of(mock(Alcada.class)));
    when(aprovacaoService.listarFila(FiltroFilaAprovacao.TODAS))
        .thenReturn(List.of(mock(ItemFilaAprovacao.class), mock(ItemFilaAprovacao.class)));
    when(extrato.countSaidasSemCorrespondente()).thenReturn(1L);
    when(extrato.countByStatusConciliacao(StatusConciliacao.AMBIGUO)).thenReturn(2L);
    when(alertas.countPendentes()).thenReturn(3L);
    when(espelhoService.contarEventosComErro()).thenReturn(1L);

    TotalPorCategoria cat1 = totalCategoria(1L, "Mão de obra terceirizada", "58093.01");
    TotalPorCategoria cat2 = totalCategoria(2L, "Água e esgoto", "34055.14");
    when(despesas.somarPagoPorCategoriaNoPeriodo(
            LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)))
        .thenReturn(List.of(cat1, cat2));
    when(despesas.findAbertasVencendoEntre(LocalDate.of(2026, 11, 16), LocalDate.of(2026, 12, 16)))
        .thenReturn(List.of());
    when(contratos.findVigentesComParcelas()).thenReturn(List.of());

    PainelInicio painel = service.montar(out2026);

    assertThat(painel.pagoNoMes()).isEqualByComparingTo("193074.81");
    assertThat(painel.comparacaoMesAnterior()).isEqualTo("R$ 3.201,12 acima de setembro");
    assertThat(painel.comparacaoPrevisto()).isEqualTo("Previsto R$ 190.000,00 (R$ 3.074,81 acima)");
    assertThat(painel.pagoFundoReservaMes()).isEqualByComparingTo("8569.55");
    assertThat(painel.percentualFundoReservaMes()).isEqualByComparingTo("4.4");
    assertThat(painel.pagoFundoReserva12Meses()).isEqualByComparingTo("153839.01");
    assertThat(painel.alertasPendentesExtra()).isEqualTo(3L);
    assertThat(painel.errosEspelho()).isEqualTo(1L);
    assertThat(painel.pendencias()).hasSize(2);
    assertThat(painel.pendencias().get(0).quantidade()).isEqualTo(2L);
    assertThat(painel.pendencias().get(0).link()).isEqualTo("/a-aprovar");
    assertThat(painel.pendencias().get(1).quantidade()).isEqualTo(1L);
    assertThat(painel.pendencias().get(1).detalhe()).isEqualTo("2 ambíguo(s) para conferir");
    assertThat(painel.pendencias().get(1).alerta()).isTrue();
    assertThat(painel.gastosPorCategoria()).hasSize(2);
    assertThat(painel.gastosPorCategoria().get(0).larguraBarra()).isEqualByComparingTo("100.0");
    assertThat(painel.gastosPorCategoria().get(1).larguraBarra()).isEqualByComparingTo("58.6");
  }

  @Test
  void montaPendenciasParaSindicoLancadorERevisorECobreComparacoesAbaixoIgualEZero() {
    YearMonth mes = YearMonth.of(2026, 11);
    when(despesas.somarValorLiquidoPagoPorOrigemNoPeriodo(any(), any(), any()))
        .thenReturn(BigDecimal.ZERO);
    when(despesas.somarPagoPorCategoriaNoPeriodo(any(), any())).thenReturn(List.of());
    when(despesas.findAbertasVencendoEntre(any(), any())).thenReturn(List.of());
    when(contratos.findVigentesComParcelas()).thenReturn(List.of());

    // SÍNDICO sem alçada cadastrada + abaixo do mês anterior + abaixo do previsto
    usuarioAtual.definir(Usuario.novo("sind@cond.com", "Síndico", Perfil.SINDICO));
    when(despesas.somarValorLiquidoPagoNoPeriodo(
            LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
        .thenReturn(new BigDecimal("1000.00"));
    when(despesas.somarValorLiquidoPagoNoPeriodo(
            LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)))
        .thenReturn(new BigDecimal("1500.00"));
    when(orcamentos.somarPrevistoPorAnoEMes(2026, 11)).thenReturn(new BigDecimal("1200.00"));
    when(alcadas.findFirstByOrderByVigenteDesdeDesc()).thenReturn(Optional.empty());
    when(alertas.countPendentes()).thenReturn(0L);

    PainelInicio sindico = service.montar(mes);
    assertThat(sindico.comparacaoMesAnterior()).isEqualTo("R$ 500,00 abaixo de outubro");
    assertThat(sindico.comparacaoPrevisto()).isEqualTo("Previsto R$ 1.200,00 (R$ 200,00 abaixo)");
    assertThat(sindico.errosEspelho()).isZero();
    assertThat(sindico.alertasPendentesExtra()).isZero();
    assertThat(sindico.pendencias().get(0).quantidade()).isZero();
    assertThat(sindico.pendencias().get(1).rotulo()).isEqualTo("Alertas sem resposta");

    // LANÇADOR + igual ao mês anterior + previsto exato
    usuarioAtual.definir(Usuario.novo("lanc@cond.com", "Lançador", Perfil.LANCADOR));
    when(despesas.somarValorLiquidoPagoNoPeriodo(
            LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
        .thenReturn(new BigDecimal("1500.00"));
    when(orcamentos.somarPrevistoPorAnoEMes(2026, 11)).thenReturn(new BigDecimal("1500.00"));
    when(despesas.countByStatus(StatusDespesa.APROVADA)).thenReturn(4L);
    when(alertas.countPendentes()).thenReturn(2L);

    PainelInicio lancador = service.montar(mes);
    assertThat(lancador.comparacaoMesAnterior()).isEqualTo("Igual a outubro");
    assertThat(lancador.comparacaoPrevisto()).isEqualTo("Previsto R$ 1.500,00 (exato)");
    assertThat(lancador.pendencias().get(0).rotulo()).isEqualTo("Aprovadas para pagar");
    assertThat(lancador.pendencias().get(0).quantidade()).isEqualTo(4L);
    assertThat(lancador.pendencias().get(0).link()).isEqualTo("/a-pagar");

    // REVISOR + sem pagamentos no mês anterior + sem orçamento
    usuarioAtual.definir(Usuario.novo("rev@cond.com", "Revisor", Perfil.REVISOR));
    when(despesas.somarValorLiquidoPagoNoPeriodo(any(), any())).thenReturn(BigDecimal.ZERO);
    when(orcamentos.somarPrevistoPorAnoEMes(2026, 11)).thenReturn(null);
    when(fechamentos.countByAssinadoEmIsNull()).thenReturn(1L);

    PainelInicio revisor = service.montar(mes);
    assertThat(revisor.comparacaoMesAnterior()).isEqualTo("Sem pagamentos em outubro");
    assertThat(revisor.comparacaoPrevisto()).isNull();
    assertThat(revisor.percentualFundoReservaMes()).isEqualByComparingTo("0.0");
    assertThat(revisor.pendencias().get(0).rotulo()).isEqualTo("Fechamentos para assinar");
    assertThat(revisor.pendencias().get(0).quantidade()).isEqualTo(1L);
    assertThat(revisor.pendencias().get(0).link()).isEqualTo("/fechamento");

    // ADMIN vê pendências do espelho e alertas
    usuarioAtual.definir(Usuario.novo("adm@cond.com", "Admin", Perfil.ADMIN));
    when(espelhoService.contarEventosComErro()).thenReturn(2L);
    PainelInicio admin = service.montar(mes);
    assertThat(admin.pendencias().get(0).rotulo()).isEqualTo("Espelho com erro ou divergência");
    assertThat(admin.pendencias().get(0).quantidade()).isEqualTo(2L);
    assertThat(admin.pendencias().get(0).link()).isEqualTo("/espelho");
  }

  @Test
  void combinaDespesasAbertasEParcelasProjetadasSemDuplicar() {
    YearMonth mes = YearMonth.of(2026, 11);
    when(despesas.somarValorLiquidoPagoNoPeriodo(any(), any())).thenReturn(BigDecimal.ZERO);
    when(despesas.somarValorLiquidoPagoPorOrigemNoPeriodo(any(), any(), any()))
        .thenReturn(BigDecimal.ZERO);
    when(despesas.somarPagoPorCategoriaNoPeriodo(any(), any())).thenReturn(List.of());
    when(alcadas.findFirstByOrderByVigenteDesdeDesc()).thenReturn(Optional.empty());

    Fornecedor fornecedor = mock(Fornecedor.class);
    when(fornecedor.getNome()).thenReturn("New Line Segurança");

    // Contrato 1: 22 de 36 paga em 16/10/2026 -> projeta 23 de 36 para 16/11/2026 (dentro de 30d)
    Contrato c1 = contratoMock(10L, fornecedor, "Monitoramento", 36, null, null);
    Despesa ultimaC1 = mock(Despesa.class);
    when(ultimaC1.getContrato()).thenReturn(c1);
    when(ultimaC1.getParcela()).thenReturn(22);
    when(ultimaC1.getVencimento()).thenReturn(null);
    when(ultimaC1.getDataPagamento()).thenReturn(LocalDate.of(2026, 10, 16));
    when(ultimaC1.getValorLiquido()).thenReturn(new BigDecimal("6067.75"));

    // Contrato 2: já tem parcela 5 de 12 aberta -> não deve duplicar na projeção
    Contrato c2 = contratoMock(20L, null, "Implantação", 12, null, null);
    Despesa ultimaC2 = mock(Despesa.class);
    when(ultimaC2.getContrato()).thenReturn(c2);
    when(ultimaC2.getParcela()).thenReturn(4);

    Despesa abertaC2 = mock(Despesa.class);
    when(abertaC2.getId()).thenReturn(99L);
    when(abertaC2.getFornecedor()).thenReturn(fornecedor);
    when(abertaC2.getContrato()).thenReturn(c2);
    when(abertaC2.getParcela()).thenReturn(5);
    when(abertaC2.getTotalParcelas()).thenReturn(12);
    when(abertaC2.getVencimento()).thenReturn(LocalDate.of(2026, 11, 20));
    when(abertaC2.getValorLiquido()).thenReturn(new BigDecimal("1000.00"));

    // Contrato 3: sem pagamentos ainda, início em 25/11/2026 -> projeta 1 de 6
    Contrato c3 = contratoMock(30L, fornecedor, "Câmeras", 6, "500.00", LocalDate.of(2026, 11, 25));

    when(despesas.findAbertasVencendoEntre(LocalDate.of(2026, 11, 16), LocalDate.of(2026, 12, 16)))
        .thenReturn(List.of(abertaC2));
    when(contratos.findVigentesComParcelas()).thenReturn(List.of(c1, c2, c3));
    when(despesas.findPorContratosComStatus(
            eq(List.of(10L, 20L, 30L)),
            eq(List.of(StatusDespesa.PAGA, StatusDespesa.CONCILIADA, StatusDespesa.MIGRADA))))
        .thenReturn(List.of(ultimaC1, ultimaC2));
    when(despesas.findPorContratosComStatus(
            eq(List.of(10L, 20L, 30L)), eq(List.of(StatusDespesa.LANCADA, StatusDespesa.APROVADA))))
        .thenReturn(List.of(abertaC2));

    PainelInicio painel = service.montar(mes);

    assertThat(painel.parcelasVencendo()).hasSize(3);
    assertThat(painel.parcelasVencendo().get(0))
        .satisfies(p -> {
          assertThat(p.contratoOuDescricao()).isEqualTo("Monitoramento");
          assertThat(p.parcelaTexto()).isEqualTo("23 de 36");
          assertThat(p.vencimento()).isEqualTo(LocalDate.of(2026, 11, 16));
          assertThat(p.valor()).isEqualByComparingTo("6067.75");
          assertThat(p.projetada()).isTrue();
          assertThat(p.link()).isEqualTo("/cadastros/contratos/10");
        });
    assertThat(painel.parcelasVencendo().get(1))
        .satisfies(p -> {
          assertThat(p.contratoOuDescricao()).isEqualTo("Implantação");
          assertThat(p.parcelaTexto()).isEqualTo("5 de 12");
          assertThat(p.projetada()).isFalse();
          assertThat(p.link()).isEqualTo("/despesas/99");
        });
    assertThat(painel.parcelasVencendo().get(2))
        .satisfies(p -> {
          assertThat(p.contratoOuDescricao()).isEqualTo("Câmeras");
          assertThat(p.parcelaTexto()).isEqualTo("1 de 6");
          assertThat(p.valor()).isEqualByComparingTo("500.00");
          assertThat(p.projetada()).isTrue();
        });
  }

  private static TotalPorCategoria totalCategoria(Long id, String nome, String valor) {
    return new TotalPorCategoria() {
      @Override
      public Long getCategoriaId() {
        return id;
      }

      @Override
      public String getCategoriaNome() {
        return nome;
      }

      @Override
      public BigDecimal getTotal() {
        return new BigDecimal(valor);
      }
    };
  }

  private static Contrato contratoMock(
      Long id,
      Fornecedor fornecedor,
      String objeto,
      Integer parcelas,
      String valorRef,
      LocalDate inicio) {
    Contrato c = mock(Contrato.class);
    when(c.getId()).thenReturn(id);
    if (fornecedor != null) {
      when(c.getFornecedor()).thenReturn(fornecedor);
    }
    when(c.getObjeto()).thenReturn(objeto);
    when(c.getParcelasTotais()).thenReturn(parcelas);
    if (valorRef != null) {
      when(c.getValorMensalReferencia()).thenReturn(new BigDecimal(valorRef));
    }
    if (inicio != null) {
      when(c.getInicio()).thenReturn(inicio);
    }
    return c;
  }
}
