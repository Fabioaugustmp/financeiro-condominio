package br.com.condominio.financeiro.despesa;

import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.contrato.Contrato;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import java.math.BigDecimal;
import java.util.List;

/** Dados auxiliares do formulário de nova despesa e das respostas parciais HTMX (FIN-030). */
public final class FormularioDespesaAux {

  private FormularioDespesaAux() {}

  public record Opcoes(
      List<Fornecedor> fornecedores,
      List<Categoria> categorias,
      List<Contrato> contratos,
      List<Conta> contas) {}

  public record SugestaoFornecedor(Long categoriaPadraoId, List<Contrato> contratos) {}

  public record SugestaoContrato(
      Long categoriaId, int parcela, int totalParcelas, BigDecimal valorReferencia) {}
}
