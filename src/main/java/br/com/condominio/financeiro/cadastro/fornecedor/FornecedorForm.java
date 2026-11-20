package br.com.condominio.financeiro.cadastro.fornecedor;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Campos do formulário de fornecedor. O CPF/CNPJ é checado no serviço, para mostrar o erro no
 * campo.
 */
public class FornecedorForm {

  @NotBlank(message = "Informe o nome do fornecedor.")
  @Size(max = 160, message = "O nome pode ter no máximo 160 caracteres.")
  private String nome;

  private String documento;

  @NotNull(message = "Escolha o tipo do fornecedor.")
  private TipoFornecedor tipo;

  private Long categoriaPadraoId;

  @Size(max = 120, message = "A chave Pix pode ter no máximo 120 caracteres.")
  private String chavePix;

  private SituacaoFornecedor situacao;

  public FornecedorDados paraDados() {
    return new FornecedorDados(nome, documento, tipo, categoriaPadraoId, chavePix, situacao);
  }

  public static FornecedorForm de(Fornecedor fornecedor) {
    FornecedorForm form = new FornecedorForm();
    form.nome = fornecedor.getNome();
    form.documento = fornecedor.getDocumento();
    form.tipo = fornecedor.getTipo();
    form.categoriaPadraoId =
        fornecedor.getCategoriaPadrao() == null ? null : fornecedor.getCategoriaPadrao().getId();
    form.chavePix = fornecedor.getChavePix();
    form.situacao = fornecedor.getSituacao();
    return form;
  }

  public String getNome() {
    return nome;
  }

  public void setNome(String nome) {
    this.nome = nome;
  }

  public String getDocumento() {
    return documento;
  }

  public void setDocumento(String documento) {
    this.documento = documento;
  }

  public TipoFornecedor getTipo() {
    return tipo;
  }

  public void setTipo(TipoFornecedor tipo) {
    this.tipo = tipo;
  }

  public Long getCategoriaPadraoId() {
    return categoriaPadraoId;
  }

  public void setCategoriaPadraoId(Long categoriaPadraoId) {
    this.categoriaPadraoId = categoriaPadraoId;
  }

  public String getChavePix() {
    return chavePix;
  }

  public void setChavePix(String chavePix) {
    this.chavePix = chavePix;
  }

  public SituacaoFornecedor getSituacao() {
    return situacao;
  }

  public void setSituacao(SituacaoFornecedor situacao) {
    this.situacao = situacao;
  }
}
