package br.com.condominio.financeiro.cadastro.categoria;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Campos do formulário de categoria, com validação de campo (Bean Validation). */
public class CategoriaForm {

  @NotBlank(message = "Informe o nome da categoria.")
  @Size(max = 120, message = "O nome pode ter no máximo 120 caracteres.")
  private String nome;

  @NotNull(message = "Escolha o grupo da categoria.")
  private GrupoCategoria grupo;

  private boolean permiteFundoReserva;

  private boolean ativa = true;

  public CategoriaDados paraDados() {
    return new CategoriaDados(nome, grupo, permiteFundoReserva, ativa);
  }

  public static CategoriaForm de(Categoria categoria) {
    CategoriaForm form = new CategoriaForm();
    form.nome = categoria.getNome();
    form.grupo = categoria.getGrupo();
    form.permiteFundoReserva = categoria.isPermiteFundoReserva();
    form.ativa = categoria.isAtiva();
    return form;
  }

  public String getNome() {
    return nome;
  }

  public void setNome(String nome) {
    this.nome = nome;
  }

  public GrupoCategoria getGrupo() {
    return grupo;
  }

  public void setGrupo(GrupoCategoria grupo) {
    this.grupo = grupo;
  }

  public boolean isPermiteFundoReserva() {
    return permiteFundoReserva;
  }

  public void setPermiteFundoReserva(boolean permiteFundoReserva) {
    this.permiteFundoReserva = permiteFundoReserva;
  }

  public boolean isAtiva() {
    return ativa;
  }

  public void setAtiva(boolean ativa) {
    this.ativa = ativa;
  }
}
