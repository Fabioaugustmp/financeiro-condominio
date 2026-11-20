package br.com.condominio.financeiro.cadastro.fornecedor;

import br.com.condominio.financeiro.comum.Documentos;

/**
 * Dados de um fornecedor vindos do formulário. {@code situacao} é ignorada para quem não é
 * FINANCEIRO (o serviço decide).
 */
public record FornecedorDados(
    String nome,
    String documento,
    TipoFornecedor tipo,
    Long categoriaPadraoId,
    String chavePix,
    SituacaoFornecedor situacao) {

  /** Só dígitos; vazio vira nulo (CNPJ ausente fica como pendência). */
  public String documentoNormalizado() {
    String digitos = Documentos.normalizar(documento);
    return digitos.isEmpty() ? null : digitos;
  }
}
