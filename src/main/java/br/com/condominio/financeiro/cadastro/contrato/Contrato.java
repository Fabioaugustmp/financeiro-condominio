package br.com.condominio.financeiro.cadastro.contrato;

import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.comum.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import org.hibernate.envers.Audited;

@Entity
@Table(name = "contrato")
@Audited
public class Contrato extends BaseEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "contrato_seq")
  @SequenceGenerator(name = "contrato_seq", sequenceName = "contrato_seq", allocationSize = 50)
  private Long id;

  @ManyToOne(optional = false)
  @JoinColumn(name = "fornecedor_id", nullable = false)
  private Fornecedor fornecedor;

  @ManyToOne(optional = false)
  @JoinColumn(name = "categoria_id", nullable = false)
  private Categoria categoria;

  @Column(nullable = false, length = 200)
  private String objeto;

  @Column(name = "valor_mensal_referencia", precision = 14, scale = 2)
  private BigDecimal valorMensalReferencia;

  @Column(name = "parcelas_totais")
  private Integer parcelasTotais;

  private LocalDate inicio;

  private LocalDate fim;

  @Column(name = "indice_reajuste", length = 60)
  private String indiceReajuste;

  @Column(name = "data_base_reajuste")
  private LocalDate dataBaseReajuste;

  @Column(name = "pagamento_em_partes", nullable = false)
  private boolean pagamentoEmPartes;

  /** Chave do PDF no armazenamento privado. */
  @Column(name = "arquivo_chave", length = 100)
  private String arquivoChave;

  @Column(name = "arquivo_nome", length = 255)
  private String arquivoNome;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private SituacaoContrato situacao;

  protected Contrato() {
    // exigido pelo JPA
  }

  public static Contrato novo(ContratoDados dados, Fornecedor fornecedor, Categoria categoria) {
    Contrato contrato = new Contrato();
    contrato.alterar(dados, fornecedor, categoria);
    return contrato;
  }

  /**
   * Atualiza os campos. O arquivo só muda quando um novo PDF é enviado; sem envio, o anterior
   * continua.
   */
  public void alterar(ContratoDados dados, Fornecedor fornecedor, Categoria categoria) {
    this.fornecedor = fornecedor;
    this.categoria = categoria;
    this.objeto = dados.objeto().trim();
    this.valorMensalReferencia =
        dados.valorMensalReferencia() == null
            ? null
            : dados.valorMensalReferencia().setScale(2, RoundingMode.HALF_EVEN);
    this.parcelasTotais = dados.parcelasTotais();
    this.inicio = dados.inicio();
    this.fim = dados.fim();
    this.indiceReajuste = dados.indiceReajuste();
    this.dataBaseReajuste = dados.dataBaseReajuste();
    this.pagamentoEmPartes = dados.pagamentoEmPartes();
    this.situacao = dados.situacao();
  }

  public void anexarPdf(String chave, String nomeOriginal) {
    this.arquivoChave = chave;
    this.arquivoNome = nomeOriginal;
  }

  public Long getId() {
    return id;
  }

  public Fornecedor getFornecedor() {
    return fornecedor;
  }

  public Categoria getCategoria() {
    return categoria;
  }

  public String getObjeto() {
    return objeto;
  }

  public BigDecimal getValorMensalReferencia() {
    return valorMensalReferencia;
  }

  public Integer getParcelasTotais() {
    return parcelasTotais;
  }

  public LocalDate getInicio() {
    return inicio;
  }

  public LocalDate getFim() {
    return fim;
  }

  public String getIndiceReajuste() {
    return indiceReajuste;
  }

  public LocalDate getDataBaseReajuste() {
    return dataBaseReajuste;
  }

  public boolean isPagamentoEmPartes() {
    return pagamentoEmPartes;
  }

  public String getArquivoChave() {
    return arquivoChave;
  }

  public String getArquivoNome() {
    return arquivoNome;
  }

  public SituacaoContrato getSituacao() {
    return situacao;
  }
}
