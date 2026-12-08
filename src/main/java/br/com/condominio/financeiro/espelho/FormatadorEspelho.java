package br.com.condominio.financeiro.espelho;

import static br.com.condominio.financeiro.config.RelogioConfig.FUSO;

import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.TipoGasto;
import br.com.condominio.financeiro.entrada.Entrada;
import br.com.condominio.financeiro.entrada.FormaRecebimento;
import br.com.condominio.financeiro.entrada.OrigemEntrada;
import br.com.condominio.financeiro.entrada.TransferenciaInterna;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Converte registros do sistema para o formato exato da planilha FinRPP (ESPELHO_PLANILHA, seções 3
 * e 4; FIN-082).
 *
 * <p>Dinheiro vai como {@link BigDecimal} (número JSON, nunca texto com R$), datas como {@code
 * dd/MM/yyyy}, carimbos em {@code America/Sao_Paulo}, parcelas e números de NF com apóstrofo
 * inicial para evitar que o Google Sheets os transforme em data ou número científico.
 */
public class FormatadorEspelho {

  private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
  private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
  private static final DateTimeFormatter CARIMBO =
      DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

  public BigDecimal dinheiro(BigDecimal valor) {
    if (valor == null) {
      return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
    }
    return valor.setScale(2, RoundingMode.HALF_EVEN);
  }

  public String data(LocalDate data) {
    return data == null ? "" : DATA.format(data);
  }

  public String carimbo(OffsetDateTime momento) {
    Objects.requireNonNull(momento, "Momento do carimbo é obrigatório.");
    return CARIMBO.format(momento.atZoneSameInstant(FUSO));
  }

  /** Formata parcelas com apóstrofo e dois dígitos ({@code '02/06}) para não virar data. */
  public String parcelas(int parcela, int totalParcelas) {
    return String.format("'%02d/%02d", parcela, totalParcelas);
  }

  /** Prefixa com apóstrofo para preservar zeros, pontos, barras e chaves de 44 dígitos. */
  public String numeroNotaFiscal(String nfNumero) {
    if (nfNumero == null || nfNumero.isBlank()) {
      return "";
    }
    String limpo = nfNumero.trim();
    return limpo.startsWith("'") ? limpo : "'" + limpo;
  }

  public String maiusculas(String texto) {
    return texto == null ? "" : texto.trim().toUpperCase(PT_BR);
  }

  /** Nome do mês em português com inicial maiúscula (da competência do registro). */
  public String mesCompetencia(LocalDate competencia) {
    Objects.requireNonNull(competencia, "Competência é obrigatória.");
    String nome = competencia.getMonth().getDisplayName(TextStyle.FULL, PT_BR);
    return Character.toUpperCase(nome.charAt(0)) + nome.substring(1);
  }

  public String formaPagamento(FormaPagamento forma) {
    return switch (forma) {
      case PIX -> "Pix";
      case BOLETO -> "Boleto";
      case DEBITO_AUTOMATICO -> "Débito Automático";
      case TED -> "TED";
      // Padrão inicial enquanto o ponto 1 da seção 8 de ESPELHO_PLANILHA.md aguarda confirmação.
      case CAIXA_PEQUENO -> "Caixa Pequeno";
    };
  }

  public String origemPagamento(OrigemRecurso origem) {
    return switch (origem) {
      case SALDO_EM_CONTA -> "Saldo Residual Em Conta";
      case PREVISAO_ORCAMENTARIA -> "Previsão Orçamentária (Demonstrativo do Mês)";
      case FUNDO_RESERVA -> "Fundo de Reserva (10%)";
    };
  }

  public String tipoGasto(TipoGasto tipo) {
    return switch (tipo) {
      case FIXO -> "Fixo";
      case EVENTUAL -> "Eventual";
    };
  }

  public String formaRecebimento(FormaRecebimento forma) {
    return switch (forma) {
      case PIX -> "Pix";
      case TED -> "TED";
    };
  }

  public String tipoEntrada(OrigemEntrada origem) {
    return switch (origem) {
      case GARANTIDORA_REPASSE, GARANTIDORA_ADIANTAMENTO -> "Garantidora de Crédito";
      default -> "Entradas Eventuais";
    };
  }

  public String movimentacaoFundo(TransferenciaInterna transferencia) {
    if (transferencia.isAplicacaoFundo()) {
      return "Aplicação";
    }
    if (transferencia.isResgateFundo()) {
      return "Resgate";
    }
    throw new ErroEspelhoException(
        "Transferência " + transferencia.getCodigo() + " não envolve o fundo de reserva.");
  }

  public String comprovantes(List<String> linksDrive) {
    if (linksDrive == null || linksDrive.isEmpty()) {
      return "";
    }
    List<String> validos = new ArrayList<>();
    for (String link : linksDrive) {
      if (link != null && !link.isBlank()) {
        validos.add(link.trim());
      }
    }
    return String.join(", ", validos);
  }

  /** Monta a linha A–P (16 colunas) da aba Despesas e confere D + K + L = M. */
  public List<Object> linhaDespesa(
      Despesa despesa, OffsetDateTime momentoEvento, List<String> linksDrive) {
    BigDecimal liquido = dinheiro(despesa.getValorLiquido());
    BigDecimal iss = dinheiro(despesa.getIssRetido());
    BigDecimal federal = dinheiro(despesa.getFederalRetido());
    BigDecimal total = dinheiro(despesa.getValorTotal());
    BigDecimal soma = liquido.add(iss).add(federal).setScale(2, RoundingMode.HALF_EVEN);
    if (soma.compareTo(total) != 0) {
      throw new ErroEspelhoException(
          "Divergência no total da despesa "
              + despesa.getCodigo()
              + ": "
              + liquido
              + " + "
              + iss
              + " + "
              + federal
              + " != "
              + total);
    }

    List<Object> linha = new ArrayList<>(AbaPlanilha.DESPESAS.quantidadeColunas());
    linha.add(carimbo(momentoEvento)); // A
    linha.add(maiusculas(despesa.getFornecedor().getNome())); // B
    linha.add(maiusculas(despesa.getDescricao())); // C
    linha.add(liquido); // D
    linha.add(parcelas(despesa.getParcela(), despesa.getTotalParcelas())); // E
    linha.add(data(despesa.getDataPagamento())); // F
    linha.add(formaPagamento(despesa.getFormaPagamento())); // G
    linha.add(origemPagamento(despesa.getOrigemRecurso())); // H
    linha.add(numeroNotaFiscal(despesa.getNfNumero())); // I
    linha.add(data(despesa.getNfData())); // J
    linha.add(iss); // K
    linha.add(federal); // L
    linha.add(total); // M
    linha.add(mesCompetencia(despesa.getCompetencia())); // N
    linha.add(tipoGasto(despesa.getTipoGasto())); // O
    linha.add(comprovantes(linksDrive)); // P
    ContratoPlanilha.validarLarguraLinha(AbaPlanilha.DESPESAS, linha);
    return linha;
  }

  /**
   * Monta a linha A–I (9 colunas) da aba Entradas a partir da entidade {@link Entrada} (FIN-085).
   */
  public List<Object> linhaEntrada(
      Entrada entrada, OffsetDateTime momentoEvento, List<String> linksDrive) {
    return linhaEntrada(
        momentoEvento,
        entrada.getPagante(),
        entrada.getValor(),
        entrada.getData(),
        entrada.getDescricao(),
        formaRecebimento(entrada.getFormaRecebimento()),
        tipoEntrada(entrada.getOrigem()),
        linksDrive,
        entrada.getCompetencia());
  }

  /** Monta a linha A–I (9 colunas) da aba Entradas (fase 4). */
  public List<Object> linhaEntrada(
      OffsetDateTime momentoEvento,
      String pagante,
      BigDecimal valor,
      LocalDate dataEntrada,
      String descricao,
      String formaRecebimento,
      String tipoEntrada,
      List<String> linksDrive,
      LocalDate competencia) {
    List<Object> linha = new ArrayList<>(AbaPlanilha.ENTRADAS.quantidadeColunas());
    linha.add(carimbo(momentoEvento)); // A
    linha.add(maiusculas(pagante)); // B
    linha.add(dinheiro(valor)); // C
    linha.add(data(dataEntrada)); // D
    linha.add(maiusculas(descricao)); // E
    linha.add(formaRecebimento == null ? "" : formaRecebimento.trim()); // F
    linha.add(tipoEntrada == null ? "" : tipoEntrada.trim()); // G
    linha.add(comprovantes(linksDrive)); // H
    linha.add(mesCompetencia(competencia)); // I
    ContratoPlanilha.validarLarguraLinha(AbaPlanilha.ENTRADAS, linha);
    return linha;
  }

  /**
   * Monta a linha A–J (10 colunas) da aba Fundo de Reserva/Poupança a partir da entidade {@link
   * TransferenciaInterna} (FIN-086).
   */
  public List<Object> linhaFundoReserva(
      TransferenciaInterna transferencia, OffsetDateTime momentoEvento, List<String> linksDrive) {
    return linhaFundoReserva(
        momentoEvento,
        movimentacaoFundo(transferencia),
        "Fundo de Reserva (10%)",
        transferencia.getData(),
        transferencia.getValor(),
        transferencia.getTarifa(),
        transferencia.getMotivo(),
        linksDrive,
        transferencia.getCompetencia());
  }

  /** Monta a linha A–J (10 colunas) da aba Fundo de Reserva/Poupança (fase 4). */
  public List<Object> linhaFundoReserva(
      OffsetDateTime momentoEvento,
      String movimentacao,
      String aplicacaoResgate,
      LocalDate dataMovimento,
      BigDecimal valorLiquido,
      BigDecimal taxasTarifas,
      String motivo,
      List<String> linksDrive,
      LocalDate competencia) {
    BigDecimal liquido = dinheiro(valorLiquido);
    BigDecimal taxas = dinheiro(taxasTarifas);
    BigDecimal bruto = liquido.add(taxas).setScale(2, RoundingMode.HALF_EVEN);
    List<Object> linha = new ArrayList<>(AbaPlanilha.FUNDO_RESERVA.quantidadeColunas());
    linha.add(carimbo(momentoEvento)); // A
    linha.add(movimentacao == null ? "" : movimentacao.trim()); // B
    linha.add(aplicacaoResgate == null ? "" : aplicacaoResgate.trim()); // C
    linha.add(data(dataMovimento)); // D
    linha.add(liquido); // E
    linha.add(taxas); // F
    linha.add(bruto); // G
    linha.add(maiusculas(motivo)); // H
    linha.add(comprovantes(linksDrive)); // I
    linha.add(mesCompetencia(competencia)); // J
    ContratoPlanilha.validarLarguraLinha(AbaPlanilha.FUNDO_RESERVA, linha);
    return linha;
  }
}
