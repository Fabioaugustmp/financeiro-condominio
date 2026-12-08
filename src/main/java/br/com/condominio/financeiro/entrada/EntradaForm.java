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

/** Formulário web de lançamento de entrada (FIN-046). */
public class EntradaForm {

  @NotNull(message = "Informe a data da entrada.")
  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
  private LocalDate data;

  @NotNull(message = "Escolha a conta.")
  private Long contaId;

  @NotBlank(message = "Informe o pagante.")
  private String pagante;

  @NotNull(message = "Escolha a forma de recebimento.")
  private FormaRecebimento formaRecebimento = FormaRecebimento.PIX;

  @NotNull(message = "Escolha a origem.")
  private OrigemEntrada origem = OrigemEntrada.GARANTIDORA_REPASSE;

  @NotBlank(message = "Informe a descrição.")
  private String descricao;

  @NotNull(message = "Informe o valor.")
  private BigDecimal valor;

  @NotBlank(message = "Informe a competência.")
  private String competencia;

  private MultipartFile comprovante;

  public EntradaDados paraDados() throws IOException {
    LocalDate comp = YearMonth.parse(competencia.trim()).atDay(1);
    ArquivoEnviado arquivo = null;
    if (comprovante != null && !comprovante.isEmpty()) {
      arquivo = new ArquivoEnviado(comprovante.getOriginalFilename(), comprovante.getBytes());
    }
    return new EntradaDados(
        data, contaId, pagante, formaRecebimento, origem, descricao, valor, comp, arquivo);
  }

  public LocalDate getData() {
    return data;
  }

  public void setData(LocalDate data) {
    this.data = data;
  }

  public Long getContaId() {
    return contaId;
  }

  public void setContaId(Long contaId) {
    this.contaId = contaId;
  }

  public String getPagante() {
    return pagante;
  }

  public void setPagante(String pagante) {
    this.pagante = pagante;
  }

  public FormaRecebimento getFormaRecebimento() {
    return formaRecebimento;
  }

  public void setFormaRecebimento(FormaRecebimento formaRecebimento) {
    this.formaRecebimento = formaRecebimento;
  }

  public OrigemEntrada getOrigem() {
    return origem;
  }

  public void setOrigem(OrigemEntrada origem) {
    this.origem = origem;
  }

  public String getDescricao() {
    return descricao;
  }

  public void setDescricao(String descricao) {
    this.descricao = descricao;
  }

  public BigDecimal getValor() {
    return valor;
  }

  public void setValor(BigDecimal valor) {
    this.valor = valor;
  }

  public String getCompetencia() {
    return competencia;
  }

  public void setCompetencia(String competencia) {
    this.competencia = competencia;
  }

  public MultipartFile getComprovante() {
    return comprovante;
  }

  public void setComprovante(MultipartFile comprovante) {
    this.comprovante = comprovante;
  }
}
