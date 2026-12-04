package br.com.condominio.financeiro.cadastro.fornecedor;

import br.com.condominio.financeiro.cadastro.categoria.Categoria;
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
import org.hibernate.envers.Audited;

@Entity
@Table(name = "fornecedor")
@Audited
public class Fornecedor extends BaseEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "fornecedor_seq")
  @SequenceGenerator(name = "fornecedor_seq", sequenceName = "fornecedor_seq", allocationSize = 50)
  private Long id;

  @Column(nullable = false, length = 160)
  private String nome;

  /** Só dígitos. Nulo enquanto o documento não foi informado (pendência de cadastro). */
  @Column(length = 14)
  private String documento;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private TipoFornecedor tipo;

  @ManyToOne
  @JoinColumn(name = "categoria_padrao_id")
  private Categoria categoriaPadrao;

  @Column(name = "chave_pix", length = 120)
  private String chavePix;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private SituacaoFornecedor situacao;

  /** Nomes antigos vindos da planilha. Só leitura: nunca alterado pelo sistema. */
  @Column(name = "grafias_antigas", columnDefinition = "text")
  private String grafiasAntigas;

  protected Fornecedor() {
    // exigido pelo JPA
  }

  public static Fornecedor novo(
      FornecedorDados dados, Categoria categoriaPadrao, SituacaoFornecedor situacao) {
    Fornecedor fornecedor = new Fornecedor();
    fornecedor.alterar(dados, categoriaPadrao, situacao);
    return fornecedor;
  }

  /** Atualiza os campos editáveis. {@code grafias_antigas} não muda. */
  public void alterar(
      FornecedorDados dados, Categoria categoriaPadrao, SituacaoFornecedor situacao) {
    this.nome = dados.nome().trim();
    this.documento = dados.documentoNormalizado();
    this.tipo = dados.tipo();
    this.categoriaPadrao = categoriaPadrao;
    this.chavePix = dados.chavePix();
    this.situacao = situacao;
  }

  /** Só a carga inicial grava as grafias da planilha anterior. Depois disso, é só leitura. */
  public void registrarGrafiasAntigas(String grafias) {
    this.grafiasAntigas = grafias == null || grafias.isBlank() ? null : grafias.trim();
  }

  public Long getId() {
    return id;
  }

  public String getNome() {
    return nome;
  }

  public String getDocumento() {
    return documento;
  }

  public TipoFornecedor getTipo() {
    return tipo;
  }

  public Categoria getCategoriaPadrao() {
    return categoriaPadrao;
  }

  public String getChavePix() {
    return chavePix;
  }

  public SituacaoFornecedor getSituacao() {
    return situacao;
  }

  public String getGrafiasAntigas() {
    return grafiasAntigas;
  }
}
