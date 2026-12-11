package br.com.condominio.financeiro.despesa;

import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.comum.ValorMonetario;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

/** Campos do formulário de lançamento de despesa (FIN-030). */
public class DespesaForm {

  @NotNull(message = "Escolha o fornecedor.")
  private Long fornecedorId;

  @NotNull(message = "Escolha a categoria.")
  private Long categoriaId;

  private Long contratoId;

  @NotBlank(message = "Descreva a despesa.")
  private String descricao;

  @NotBlank(message = "Informe a competência (mês/ano).")
  private String competencia;

  private String nfNumero;

  private LocalDate nfData;

  private int parcela = 1;

  private int totalParcelas = 1;

  private LocalDate vencimento;

  private LocalDate dataPagamento;

  @NotNull(message = "Escolha a forma de pagamento.")
  private FormaPagamento formaPagamento = FormaPagamento.BOLETO;

  private Long contaId;

  @NotNull(message = "Escolha a origem do recurso.")
  private OrigemRecurso origemRecurso = OrigemRecurso.PREVISAO_ORCAMENTARIA;

  @NotNull(message = "Informe o valor líquido.")
  @ValorMonetario
  private BigDecimal valorLiquido;

  @ValorMonetario private BigDecimal issRetido = BigDecimal.ZERO;

  @ValorMonetario private BigDecimal federalRetido = BigDecimal.ZERO;

  @NotNull(message = "Escolha o tipo de gasto.")
  private TipoGasto tipoGasto = TipoGasto.EVENTUAL;

  private String justificativaValor;

  private TipoComprovante tipoComprovante = TipoComprovante.NF;

  private MultipartFile arquivo;

  private TipoComprovante tipoComprovanteExtra = TipoComprovante.ATA;

  private MultipartFile arquivoExtra;

  public DespesaDados paraDados() throws IOException {
    LocalDate dataCompetencia = parseCompetencia(competencia);
    List<AnexoComprovante> anexos = new ArrayList<>();
    adicionarAnexo(anexos, tipoComprovante, arquivo);
    adicionarAnexo(anexos, tipoComprovanteExtra, arquivoExtra);
    return new DespesaDados(
        fornecedorId,
        categoriaId,
        contratoId,
        descricao,
        dataCompetencia,
        nfNumero,
        nfData,
        parcela,
        totalParcelas,
        vencimento,
        dataPagamento,
        formaPagamento,
        contaId,
        origemRecurso,
        valorLiquido,
        issRetido == null ? BigDecimal.ZERO : issRetido,
        federalRetido == null ? BigDecimal.ZERO : federalRetido,
        tipoGasto,
        justificativaValor,
        anexos);
  }

  public BigDecimal getValorTotalCalculado() {
    return DespesaService.calcularValorTotal(valorLiquido, issRetido, federalRetido);
  }

  private static void adicionarAnexo(
      List<AnexoComprovante> anexos, TipoComprovante tipo, MultipartFile multipart)
      throws IOException {
    if (multipart == null || multipart.isEmpty()) {
      return;
    }
    anexos.add(
        AnexoComprovante.deArquivo(
            tipo == null ? TipoComprovante.OUTRO : tipo,
            new ArquivoEnviado(multipart.getOriginalFilename(), multipart.getBytes())));
  }

  private static LocalDate parseCompetencia(String valor) {
    if (valor == null || valor.isBlank()) {
      return null;
    }
    String limpo = valor.trim();
    if (limpo.length() == 7 && limpo.charAt(4) == '-') {
      return YearMonth.parse(limpo).atDay(1);
    }
    if (limpo.length() == 7 && limpo.charAt(2) == '/') {
      int mes = Integer.parseInt(limpo.substring(0, 2));
      int ano = Integer.parseInt(limpo.substring(3));
      return LocalDate.of(ano, mes, 1);
    }
    return LocalDate.parse(limpo).withDayOfMonth(1);
  }

  public Long getFornecedorId() {
    return fornecedorId;
  }

  public void setFornecedorId(Long fornecedorId) {
    this.fornecedorId = fornecedorId;
  }

  public Long getCategoriaId() {
    return categoriaId;
  }

  public void setCategoriaId(Long categoriaId) {
    this.categoriaId = categoriaId;
  }

  public Long getContratoId() {
    return contratoId;
  }

  public void setContratoId(Long contratoId) {
    this.contratoId = contratoId;
  }

  public String getDescricao() {
    return descricao;
  }

  public void setDescricao(String descricao) {
    this.descricao = descricao;
  }

  public String getCompetencia() {
    return competencia;
  }

  public void setCompetencia(String competencia) {
    this.competencia = competencia;
  }

  public String getNfNumero() {
    return nfNumero;
  }

  public void setNfNumero(String nfNumero) {
    this.nfNumero = nfNumero;
  }

  public LocalDate getNfData() {
    return nfData;
  }

  public void setNfData(LocalDate nfData) {
    this.nfData = nfData;
  }

  public int getParcela() {
    return parcela;
  }

  public void setParcela(int parcela) {
    this.parcela = parcela;
  }

  public int getTotalParcelas() {
    return totalParcelas;
  }

  public void setTotalParcelas(int totalParcelas) {
    this.totalParcelas = totalParcelas;
  }

  public LocalDate getVencimento() {
    return vencimento;
  }

  public void setVencimento(LocalDate vencimento) {
    this.vencimento = vencimento;
  }

  public LocalDate getDataPagamento() {
    return dataPagamento;
  }

  public void setDataPagamento(LocalDate dataPagamento) {
    this.dataPagamento = dataPagamento;
  }

  public FormaPagamento getFormaPagamento() {
    return formaPagamento;
  }

  public void setFormaPagamento(FormaPagamento formaPagamento) {
    this.formaPagamento = formaPagamento;
  }

  public Long getContaId() {
    return contaId;
  }

  public void setContaId(Long contaId) {
    this.contaId = contaId;
  }

  public OrigemRecurso getOrigemRecurso() {
    return origemRecurso;
  }

  public void setOrigemRecurso(OrigemRecurso origemRecurso) {
    this.origemRecurso = origemRecurso;
  }

  public BigDecimal getValorLiquido() {
    return valorLiquido;
  }

  public void setValorLiquido(BigDecimal valorLiquido) {
    this.valorLiquido = valorLiquido;
  }

  public BigDecimal getIssRetido() {
    return issRetido;
  }

  public void setIssRetido(BigDecimal issRetido) {
    this.issRetido = issRetido;
  }

  public BigDecimal getFederalRetido() {
    return federalRetido;
  }

  public void setFederalRetido(BigDecimal federalRetido) {
    this.federalRetido = federalRetido;
  }

  public TipoGasto getTipoGasto() {
    return tipoGasto;
  }

  public void setTipoGasto(TipoGasto tipoGasto) {
    this.tipoGasto = tipoGasto;
  }

  public String getJustificativaValor() {
    return justificativaValor;
  }

  public void setJustificativaValor(String justificativaValor) {
    this.justificativaValor = justificativaValor;
  }

  public TipoComprovante getTipoComprovante() {
    return tipoComprovante;
  }

  public void setTipoComprovante(TipoComprovante tipoComprovante) {
    this.tipoComprovante = tipoComprovante;
  }

  public MultipartFile getArquivo() {
    return arquivo;
  }

  public void setArquivo(MultipartFile arquivo) {
    this.arquivo = arquivo;
  }

  public TipoComprovante getTipoComprovanteExtra() {
    return tipoComprovanteExtra;
  }

  public void setTipoComprovanteExtra(TipoComprovante tipoComprovanteExtra) {
    this.tipoComprovanteExtra = tipoComprovanteExtra;
  }

  public MultipartFile getArquivoExtra() {
    return arquivoExtra;
  }

  public void setArquivoExtra(MultipartFile arquivoExtra) {
    this.arquivoExtra = arquivoExtra;
  }
}
