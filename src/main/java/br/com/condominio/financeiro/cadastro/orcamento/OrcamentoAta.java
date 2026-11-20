package br.com.condominio.financeiro.cadastro.orcamento;

import br.com.condominio.financeiro.comum.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.envers.Audited;

/** Ata da assembleia que aprovou o orçamento de um ano. */
@Entity
@Table(name = "orcamento_ata")
@Audited
public class OrcamentoAta extends BaseEntity {

  @Id private int ano;

  @Column(name = "arquivo_chave", nullable = false, length = 100)
  private String arquivoChave;

  @Column(name = "arquivo_nome", length = 255)
  private String arquivoNome;

  protected OrcamentoAta() {
    // exigido pelo JPA
  }

  public OrcamentoAta(int ano, String arquivoChave, String arquivoNome) {
    this.ano = ano;
    this.arquivoChave = arquivoChave;
    this.arquivoNome = arquivoNome;
  }

  public void trocarArquivo(String chave, String nome) {
    this.arquivoChave = chave;
    this.arquivoNome = nome;
  }

  public int getAno() {
    return ano;
  }

  public String getArquivoChave() {
    return arquivoChave;
  }

  public String getArquivoNome() {
    return arquivoNome;
  }
}
