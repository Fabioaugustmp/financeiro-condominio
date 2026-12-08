package br.com.condominio.financeiro.carga;

import br.com.condominio.financeiro.alerta.AlertaService;
import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.cadastro.contrato.Contrato;
import br.com.condominio.financeiro.cadastro.contrato.ContratoRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorRepository;
import br.com.condominio.financeiro.despesa.Comprovante;
import br.com.condominio.financeiro.despesa.ComprovanteRepository;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaDados;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.DespesaService;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.TipoComprovante;
import br.com.condominio.financeiro.despesa.TipoGasto;
import br.com.condominio.financeiro.entrada.TransferenciaInternaRepository;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Importa {@code dados/despesas_migradas.csv} (FIN-038). Chave natural: {@code codigo} (ex.: {@code
 * D0001}). Regras de bloqueio não se aplicam; regras de alerta rodam normalmente. Linhas da
 * categoria "Transferência interna" ficam marcadas com {@code transferenciaMigrada = true} para
 * conversão na FIN-048.
 */
@Component
@Order(6)
class CargaDespesasMigradas implements ImportadorCarga {

  private static final String CATEGORIA_TRANSFERENCIA = "Transferência interna";
  private static final String CONTA_PADRAO = "Sicoob conta corrente";

  private static final Map<String, FormaPagamento> FORMAS =
      Map.of(
          "pix", FormaPagamento.PIX,
          "boleto", FormaPagamento.BOLETO,
          "ted", FormaPagamento.TED,
          "débito automático", FormaPagamento.DEBITO_AUTOMATICO,
          "debito automatico", FormaPagamento.DEBITO_AUTOMATICO,
          "caixa pequeno", FormaPagamento.CAIXA_PEQUENO);

  private static final Map<String, OrigemRecurso> ORIGENS =
      Map.of(
          "saldo em conta", OrigemRecurso.SALDO_EM_CONTA,
          "previsão orçamentária", OrigemRecurso.PREVISAO_ORCAMENTARIA,
          "previsao orcamentaria", OrigemRecurso.PREVISAO_ORCAMENTARIA,
          "fundo de reserva", OrigemRecurso.FUNDO_RESERVA);

  private static final Map<String, TipoGasto> TIPOS_GASTO =
      Map.of(
          "fixo", TipoGasto.FIXO,
          "eventual", TipoGasto.EVENTUAL);

  private final DespesaRepository despesas;
  private final ComprovanteRepository comprovantes;
  private final FornecedorRepository fornecedores;
  private final CategoriaRepository categorias;
  private final ContratoRepository contratos;
  private final ContaRepository contas;
  private final AlertaService alertaService;
  private final TransferenciaInternaRepository transferencias;
  private final Path arquivo;

  CargaDespesasMigradas(
      DespesaRepository despesas,
      ComprovanteRepository comprovantes,
      FornecedorRepository fornecedores,
      CategoriaRepository categorias,
      ContratoRepository contratos,
      ContaRepository contas,
      AlertaService alertaService,
      TransferenciaInternaRepository transferencias,
      @Value("${carga.pasta:dados}") String pasta) {
    this.despesas = despesas;
    this.comprovantes = comprovantes;
    this.fornecedores = fornecedores;
    this.categorias = categorias;
    this.contratos = contratos;
    this.contas = contas;
    this.alertaService = alertaService;
    this.transferencias = transferencias;
    this.arquivo = Path.of(pasta, "despesas_migradas.csv");
  }

  @Override
  public String nome() {
    return "despesas";
  }

  @Override
  @Transactional
  public ResumoImportacao importar() {
    if (!Files.exists(arquivo)) {
      return ResumoImportacao.vazio();
    }
    int criados = 0;
    int ignorados = 0;
    long maiorNumeroCodigo = 0;
    List<String> erros = new ArrayList<>();
    Conta contaPadrao = contas.findByNomeIgnoreCase(CONTA_PADRAO).orElse(null);

    for (LeitorCsv.Linha linha : LeitorCsv.ler(arquivo)) {
      String codigo = linha.get("id");
      if (codigo.isBlank()) {
        erros.add("Linha " + linha.numero() + ": código da despesa vazio.");
        continue;
      }
      maiorNumeroCodigo = Math.max(maiorNumeroCodigo, extrairNumeroCodigo(codigo));
      if (despesas.existsByCodigo(codigo) || transferencias.existsByOrigemMigracaoCodigo(codigo)) {
        ignorados++;
        continue;
      }

      Optional<Fornecedor> fornecedor = fornecedores.findByNomeIgnoreCase(linha.get("fornecedor"));
      if (fornecedor.isEmpty()) {
        erros.add(
            "Linha "
                + linha.numero()
                + " ("
                + codigo
                + "): fornecedor \""
                + linha.get("fornecedor")
                + "\" não encontrado.");
        continue;
      }
      Optional<Categoria> categoria = categorias.findByNomeIgnoreCase(linha.get("categoria"));
      if (categoria.isEmpty()) {
        erros.add(
            "Linha "
                + linha.numero()
                + " ("
                + codigo
                + "): categoria \""
                + linha.get("categoria")
                + "\" não encontrada.");
        continue;
      }

      FormaPagamento forma = FORMAS.get(linha.get("forma_pagamento").toLowerCase(Locale.ROOT));
      OrigemRecurso origem = ORIGENS.get(linha.get("origem_recurso").toLowerCase(Locale.ROOT));
      TipoGasto tipoGasto = TIPOS_GASTO.get(linha.get("tipo_gasto").toLowerCase(Locale.ROOT));
      if (forma == null || origem == null || tipoGasto == null) {
        erros.add(
            "Linha "
                + linha.numero()
                + " ("
                + codigo
                + "): forma, origem ou tipo de gasto desconhecido.");
        continue;
      }

      LocalDate dataLancamento;
      LocalDate nfData;
      LocalDate dataPagamento;
      LocalDate competencia;
      BigDecimal valorLiquido;
      BigDecimal issRetido;
      BigDecimal federalRetido;
      BigDecimal valorPlanilhaAntiga;
      int parcela;
      int totalParcelas;
      try {
        dataLancamento = LocalDate.parse(linha.get("data_lancamento"));
        nfData = lerDataOpcional(linha.get("nf_data"));
        dataPagamento = lerDataOpcional(linha.get("data_pagamento"));
        competencia = lerCompetencia(linha.get("competencia"), nfData, dataLancamento);
        valorLiquido = new BigDecimal(linha.get("valor_liquido"));
        issRetido = lerValorOuZero(linha.get("iss_retido"));
        federalRetido = lerValorOuZero(linha.get("federal_retido"));
        valorPlanilhaAntiga = lerValorOpcional(linha.get("valor_total_planilha_antiga"));
        parcela = Integer.parseInt(linha.get("parcela"));
        totalParcelas = Integer.parseInt(linha.get("total_parcelas"));
      } catch (DateTimeParseException | NumberFormatException e) {
        erros.add(
            "Linha "
                + linha.numero()
                + " ("
                + codigo
                + "): dado inválido ("
                + e.getMessage()
                + ").");
        continue;
      }

      BigDecimal valorTotal =
          DespesaService.calcularValorTotal(valorLiquido, issRetido, federalRetido);
      Contrato contrato = resolverContrato(fornecedor.get(), categoria.get(), valorTotal);
      boolean transferencia = CATEGORIA_TRANSFERENCIA.equalsIgnoreCase(categoria.get().getNome());

      DespesaDados dados =
          new DespesaDados(
              fornecedor.get().getId(),
              categoria.get().getId(),
              contrato == null ? null : contrato.getId(),
              linha.get("descricao"),
              competencia,
              linha.get("nf_numero"),
              nfData,
              parcela,
              totalParcelas,
              null,
              dataPagamento,
              forma,
              contaPadrao == null ? null : contaPadrao.getId(),
              origem,
              valorLiquido,
              issRetido,
              federalRetido,
              tipoGasto,
              null,
              List.of());

      Despesa salva =
          despesas.saveAndFlush(
              Despesa.migrada(
                  codigo,
                  dataLancamento,
                  fornecedor.get(),
                  categoria.get(),
                  contrato,
                  contaPadrao,
                  dados,
                  valorTotal,
                  linha.get("data_pagamento_original"),
                  linha.get("achados_migracao"),
                  valorPlanilhaAntiga,
                  transferencia));

      salvarLinksComprovantes(salva, linha.get("comprovantes"));
      alertaService.avaliar(salva);
      if (dataPagamento == null && !linha.get("data_pagamento_original").isBlank()) {
        alertaService.registrarSeNovo(
            salva,
            "DATA_INVALIDA",
            "Data de pagamento inválida na planilha anterior ("
                + linha.get("data_pagamento_original")
                + "). Confira o comprovante e informe a data correta.");
      }
      criados++;
    }

    if (maiorNumeroCodigo > 0) {
      despesas.garantirSequenciaCodigoMinima(maiorNumeroCodigo);
    }
    return new ResumoImportacao(criados, ignorados, erros);
  }

  private Contrato resolverContrato(
      Fornecedor fornecedor, Categoria categoria, BigDecimal valorTotal) {
    List<Contrato> candidatos =
        contratos.findByFornecedorIdAndCategoriaId(fornecedor.getId(), categoria.getId());
    if (candidatos.isEmpty()) {
      return null;
    }
    if (candidatos.size() == 1) {
      return candidatos.get(0);
    }
    Contrato melhor = null;
    BigDecimal menorDiferenca = null;
    for (Contrato candidato : candidatos) {
      BigDecimal ref = candidato.getValorMensalReferencia();
      if (ref == null || ref.signum() <= 0) {
        continue;
      }
      BigDecimal diferenca = valorTotal.subtract(ref).abs();
      if (menorDiferenca == null || diferenca.compareTo(menorDiferenca) < 0) {
        menorDiferenca = diferenca;
        melhor = candidato;
      }
    }
    return melhor;
  }

  private void salvarLinksComprovantes(Despesa despesa, String linksBrutos) {
    if (linksBrutos == null || linksBrutos.isBlank()) {
      return;
    }
    for (String parte : linksBrutos.split("[,;]")) {
      String url = parte.trim();
      if (!url.isBlank()) {
        comprovantes.save(Comprovante.deUrlExterna(despesa, TipoComprovante.OUTRO, url));
      }
    }
  }

  private static LocalDate lerDataOpcional(String texto) {
    return texto.isBlank() ? null : LocalDate.parse(texto);
  }

  private static LocalDate lerCompetencia(
      String texto, LocalDate nfData, LocalDate dataLancamento) {
    if (!texto.isBlank()) {
      return YearMonth.parse(texto).atDay(1);
    }
    LocalDate fallback = nfData != null ? nfData : dataLancamento;
    return fallback.withDayOfMonth(1);
  }

  private static BigDecimal lerValorOuZero(String texto) {
    return texto.isBlank() ? BigDecimal.ZERO : new BigDecimal(texto);
  }

  private static BigDecimal lerValorOpcional(String texto) {
    return texto.isBlank() ? null : new BigDecimal(texto);
  }

  private static long extrairNumeroCodigo(String codigo) {
    String digitos = codigo.replaceAll("\\D", "");
    return digitos.isEmpty() ? 0 : Long.parseLong(digitos);
  }
}
