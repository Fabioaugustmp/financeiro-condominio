package br.com.condominio.financeiro.cadastro.conta;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Campos do formulário de conta. */
public class ContaForm {

  @NotBlank(message = "Informe o nome da conta.")
  private String nome;

  private String banco;

  private String agencia;

  private String numero;

  @NotNull(message = "Escolha o tipo da conta.")
  private TipoConta tipo;

  @NotNull(message = "Informe o saldo inicial.")
  @PositiveOrZero(message = "O saldo inicial não pode ser negativo.")
  private BigDecimal saldoInicial = BigDecimal.ZERO;

  @NotNull(message = "Informe a data do saldo inicial.")
  private LocalDate dataSaldoInicial;

  public ContaDados paraDados() {
    return new ContaDados(nome, banco, agencia, numero, tipo, saldoInicial, dataSaldoInicial);
  }

  public static ContaForm de(Conta conta) {
    ContaForm form = new ContaForm();
    form.nome = conta.getNome();
    form.banco = conta.getBanco();
    form.agencia = conta.getAgencia();
    form.numero = conta.getNumero();
    form.tipo = conta.getTipo();
    form.saldoInicial = conta.getSaldoInicial();
    form.dataSaldoInicial = conta.getDataSaldoInicial();
    return form;
  }

  public String getNome() {
    return nome;
  }

  public void setNome(String nome) {
    this.nome = nome;
  }

  public String getBanco() {
    return banco;
  }

  public void setBanco(String banco) {
    this.banco = banco;
  }

  public String getAgencia() {
    return agencia;
  }

  public void setAgencia(String agencia) {
    this.agencia = agencia;
  }

  public String getNumero() {
    return numero;
  }

  public void setNumero(String numero) {
    this.numero = numero;
  }

  public TipoConta getTipo() {
    return tipo;
  }

  public void setTipo(TipoConta tipo) {
    this.tipo = tipo;
  }

  public BigDecimal getSaldoInicial() {
    return saldoInicial;
  }

  public void setSaldoInicial(BigDecimal saldoInicial) {
    this.saldoInicial = saldoInicial;
  }

  public LocalDate getDataSaldoInicial() {
    return dataSaldoInicial;
  }

  public void setDataSaldoInicial(LocalDate dataSaldoInicial) {
    this.dataSaldoInicial = dataSaldoInicial;
  }
}
