package br.com.condominio.financeiro.cadastro.contrato;

import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.web.multipart.MultipartFile;

/** Campos do formulário de contrato, incluindo o PDF enviado. */
public class ContratoForm {

  @NotNull(message = "Escolha o fornecedor.")
  private Long fornecedorId;

  @NotNull(message = "Escolha a categoria.")
  private Long categoriaId;

  @jakarta.validation.constraints.NotBlank(message = "Descreva o objeto do contrato.")
  private String objeto;

  @NotNull(message = "Informe o valor mensal de referência.")
  @PositiveOrZero(message = "O valor não pode ser negativo.")
  private BigDecimal valorMensalReferencia;

  private Integer parcelasTotais;

  @NotNull(message = "Informe a data de início.")
  private LocalDate inicio;

  private LocalDate fim;

  private String indiceReajuste;

  private LocalDate dataBaseReajuste;

  private boolean pagamentoEmPartes;

  @NotNull(message = "Escolha a situação.")
  private SituacaoContrato situacao = SituacaoContrato.VIGENTE;

  private MultipartFile pdf;

  /** Converte o envio para o formato do serviço, lendo o arquivo para a memória (máximo 10 MB). */
  public ContratoDados paraDados() throws IOException {
    ArquivoEnviado arquivo =
        pdf == null || pdf.isEmpty()
            ? null
            : new ArquivoEnviado(pdf.getOriginalFilename(), pdf.getBytes());
    return new ContratoDados(
        fornecedorId,
        categoriaId,
        objeto,
        valorMensalReferencia,
        parcelasTotais,
        inicio,
        fim,
        indiceReajuste,
        dataBaseReajuste,
        pagamentoEmPartes,
        situacao,
        arquivo);
  }

  public static ContratoForm de(Contrato contrato) {
    ContratoForm form = new ContratoForm();
    form.fornecedorId = contrato.getFornecedor().getId();
    form.categoriaId = contrato.getCategoria().getId();
    form.objeto = contrato.getObjeto();
    form.valorMensalReferencia = contrato.getValorMensalReferencia();
    form.parcelasTotais = contrato.getParcelasTotais();
    form.inicio = contrato.getInicio();
    form.fim = contrato.getFim();
    form.indiceReajuste = contrato.getIndiceReajuste();
    form.dataBaseReajuste = contrato.getDataBaseReajuste();
    form.pagamentoEmPartes = contrato.isPagamentoEmPartes();
    form.situacao = contrato.getSituacao();
    return form;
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

  public String getObjeto() {
    return objeto;
  }

  public void setObjeto(String objeto) {
    this.objeto = objeto;
  }

  public BigDecimal getValorMensalReferencia() {
    return valorMensalReferencia;
  }

  public void setValorMensalReferencia(BigDecimal valorMensalReferencia) {
    this.valorMensalReferencia = valorMensalReferencia;
  }

  public Integer getParcelasTotais() {
    return parcelasTotais;
  }

  public void setParcelasTotais(Integer parcelasTotais) {
    this.parcelasTotais = parcelasTotais;
  }

  public LocalDate getInicio() {
    return inicio;
  }

  public void setInicio(LocalDate inicio) {
    this.inicio = inicio;
  }

  public LocalDate getFim() {
    return fim;
  }

  public void setFim(LocalDate fim) {
    this.fim = fim;
  }

  public String getIndiceReajuste() {
    return indiceReajuste;
  }

  public void setIndiceReajuste(String indiceReajuste) {
    this.indiceReajuste = indiceReajuste;
  }

  public LocalDate getDataBaseReajuste() {
    return dataBaseReajuste;
  }

  public void setDataBaseReajuste(LocalDate dataBaseReajuste) {
    this.dataBaseReajuste = dataBaseReajuste;
  }

  public boolean isPagamentoEmPartes() {
    return pagamentoEmPartes;
  }

  public void setPagamentoEmPartes(boolean pagamentoEmPartes) {
    this.pagamentoEmPartes = pagamentoEmPartes;
  }

  public SituacaoContrato getSituacao() {
    return situacao;
  }

  public void setSituacao(SituacaoContrato situacao) {
    this.situacao = situacao;
  }

  public MultipartFile getPdf() {
    return pdf;
  }

  public void setPdf(MultipartFile pdf) {
    this.pdf = pdf;
  }
}
