package br.com.condominio.financeiro.entrada;

import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.multipart.MultipartFile;

/** Formulário web de transferência interna (FIN-047). */
public class TransferenciaForm {

  @NotNull(message = "Informe a data da transferência.")
  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
  private LocalDate data;

  @NotBlank(message = "Informe a competência.")
  private String competencia;

  @NotNull(message = "Escolha a conta de origem.")
  private Long contaOrigemId;

  @NotNull(message = "Escolha a conta de destino.")
  private Long contaDestinoId;

  @NotNull(message = "Informe o valor líquido.")
  private BigDecimal valor;

  private BigDecimal tarifa = BigDecimal.ZERO;

  @NotBlank(message = "Informe o motivo.")
  private String motivo;

  private MultipartFile comprovante;

  public TransferenciaDados paraDados() throws IOException {
    LocalDate comp = YearMonth.parse(competencia.trim()).atDay(1);
    ArquivoEnviado arquivo = null;
    if (comprovante != null && !comprovante.isEmpty()) {
      arquivo = new ArquivoEnviado(comprovante.getOriginalFilename(), comprovante.getBytes());
    }
    return new TransferenciaDados(
        data, comp, contaOrigemId, contaDestinoId, valor, tarifa, motivo, arquivo);
  }

  public LocalDate getData() {
    return data;
  }

  public void setData(LocalDate data) {
    this.data = data;
  }

  public String getCompetencia() {
    return competencia;
  }

  public void setCompetencia(String competencia) {
    this.competencia = competencia;
  }

  public Long getContaOrigemId() {
    return contaOrigemId;
  }

  public void setContaOrigemId(Long contaOrigemId) {
    this.contaOrigemId = contaOrigemId;
  }

  public Long getContaDestinoId() {
    return contaDestinoId;
  }

  public void setContaDestinoId(Long contaDestinoId) {
    this.contaDestinoId = contaDestinoId;
  }

  public BigDecimal getValor() {
    return valor;
  }

  public void setValor(BigDecimal valor) {
    this.valor = valor;
  }

  public BigDecimal getTarifa() {
    return tarifa;
  }

  public void setTarifa(BigDecimal tarifa) {
    this.tarifa = tarifa;
  }

  public String getMotivo() {
    return motivo;
  }

  public void setMotivo(String motivo) {
    this.motivo = motivo;
  }

  public MultipartFile getComprovante() {
    return comprovante;
  }

  public void setComprovante(MultipartFile comprovante) {
    this.comprovante = comprovante;
  }
}
