package br.com.condominio.financeiro.espelho;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

/**
 * Evento gravado na mesma transação da mudança de negócio (padrão outbox) para envio assíncrono e
 * ordenado à planilha FinRPP (FIN-083).
 */
@Entity
@Table(name = "espelho_evento")
public class EspelhoEvento {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "espelho_evento_seq")
  @SequenceGenerator(
      name = "espelho_evento_seq",
      sequenceName = "espelho_evento_seq",
      allocationSize = 50)
  private Long id;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  private AbaPlanilha aba;

  @Column(name = "tipo_registro", nullable = false, length = 30)
  private String tipoRegistro;

  @Column(name = "registro_id", nullable = false)
  private Long registroId;

  @Column(name = "fin_id", nullable = false, length = 40)
  private String finId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private OperacaoEspelho operacao;

  @Column(name = "conteudo_json", nullable = false, columnDefinition = "text")
  private String conteudoJson;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private StatusEspelhoEvento status;

  @Column(nullable = false)
  private int tentativas;

  @Column(name = "proxima_tentativa_em")
  private OffsetDateTime proximaTentativaEm;

  @Column(name = "ultimo_erro", columnDefinition = "text")
  private String ultimoErro;

  @Column(name = "linha_planilha")
  private Integer linhaPlanilha;

  @Column(name = "criado_em", nullable = false)
  private OffsetDateTime criadoEm;

  @Column(name = "enviado_em")
  private OffsetDateTime enviadoEm;

  protected EspelhoEvento() {
    // exigido pelo JPA
  }

  public static EspelhoEvento pendente(
      AbaPlanilha aba,
      String tipoRegistro,
      Long registroId,
      String finId,
      OperacaoEspelho operacao,
      String conteudoJson,
      OffsetDateTime criadoEm) {
    EspelhoEvento e = new EspelhoEvento();
    e.aba = aba;
    e.tipoRegistro = tipoRegistro.trim();
    e.registroId = registroId;
    e.finId = finId.trim();
    e.operacao = operacao;
    e.conteudoJson = conteudoJson;
    e.status = StatusEspelhoEvento.PENDENTE;
    e.tentativas = 0;
    e.criadoEm = criadoEm;
    return e;
  }

  public void marcarEnviado(int linhaPlanilha, OffsetDateTime enviadoEm) {
    this.status = StatusEspelhoEvento.ENVIADO;
    this.linhaPlanilha = linhaPlanilha;
    this.enviadoEm = enviadoEm;
    this.ultimoErro = null;
    this.proximaTentativaEm = null;
  }

  public void marcarSimulado(OffsetDateTime momento) {
    this.status = StatusEspelhoEvento.ENVIADO;
    this.enviadoEm = momento;
    this.ultimoErro = "Simulação: nenhuma escrita enviada à planilha.";
    this.proximaTentativaEm = null;
  }

  public void marcarBloqueado(String motivo) {
    this.status = StatusEspelhoEvento.BLOQUEADO;
    this.ultimoErro = motivo;
    this.proximaTentativaEm = null;
  }

  public void marcarDivergente(int linhaPlanilha, String motivo) {
    this.status = StatusEspelhoEvento.DIVERGENTE;
    this.linhaPlanilha = linhaPlanilha;
    this.ultimoErro = motivo;
    this.proximaTentativaEm = null;
  }

  /**
   * Recoloca um evento com erro, divergência ou bloqueio na fila para reenvio imediato (FIN-089).
   */
  public void reagendarReenvio() {
    this.status = StatusEspelhoEvento.PENDENTE;
    this.tentativas = 0;
    this.proximaTentativaEm = null;
    this.ultimoErro = null;
  }

  /**
   * Registra uma falha de envio com espera exponencial (1, 2, 4, 8 min). Ao atingir {@code
   * maxTentativas}, muda para {@code ERRO} e devolve {@code true}.
   */
  public boolean registrarFalha(String erro, OffsetDateTime agora, int maxTentativas) {
    this.tentativas++;
    this.ultimoErro = erro == null || erro.isBlank() ? "Falha desconhecida ao enviar." : erro;
    if (this.tentativas >= maxTentativas) {
      this.status = StatusEspelhoEvento.ERRO;
      this.proximaTentativaEm = null;
      return true;
    }
    long minutosEspera = 1L << Math.min(this.tentativas - 1, 6);
    this.proximaTentativaEm = agora.plusMinutes(minutosEspera);
    return false;
  }

  public Long getId() {
    return id;
  }

  public AbaPlanilha getAba() {
    return aba;
  }

  public String getTipoRegistro() {
    return tipoRegistro;
  }

  public Long getRegistroId() {
    return registroId;
  }

  public String getFinId() {
    return finId;
  }

  public OperacaoEspelho getOperacao() {
    return operacao;
  }

  public String getConteudoJson() {
    return conteudoJson;
  }

  public StatusEspelhoEvento getStatus() {
    return status;
  }

  public int getTentativas() {
    return tentativas;
  }

  public OffsetDateTime getProximaTentativaEm() {
    return proximaTentativaEm;
  }

  public String getUltimoErro() {
    return ultimoErro;
  }

  public Integer getLinhaPlanilha() {
    return linhaPlanilha;
  }

  public OffsetDateTime getCriadoEm() {
    return criadoEm;
  }

  public OffsetDateTime getEnviadoEm() {
    return enviadoEm;
  }
}
