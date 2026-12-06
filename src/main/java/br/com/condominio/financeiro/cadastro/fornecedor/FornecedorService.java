package br.com.condominio.financeiro.cadastro.fornecedor;

import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.comum.Documentos;
import br.com.condominio.financeiro.comum.HistoricoEnvers;
import br.com.condominio.financeiro.comum.RegistroNaoEncontradoException;
import br.com.condominio.financeiro.comum.RevisaoEntidade;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cadastro de fornecedores. Quem lança propõe um fornecedor novo, que nasce PENDENTE. Só o
 * FINANCEIRO ativa e edita.
 */
@Service
public class FornecedorService {

  private final FornecedorRepository fornecedores;
  private final CategoriaRepository categorias;
  private final VerificadorPerfil verificador;
  private final HistoricoEnvers historicoEnvers;

  public FornecedorService(
      FornecedorRepository fornecedores,
      CategoriaRepository categorias,
      VerificadorPerfil verificador,
      HistoricoEnvers historicoEnvers) {
    this.fornecedores = fornecedores;
    this.categorias = categorias;
    this.verificador = verificador;
    this.historicoEnvers = historicoEnvers;
  }

  @Transactional(readOnly = true)
  public List<Fornecedor> listar(String busca, boolean somenteSemDocumento) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    boolean temBusca = busca != null && !busca.isBlank();
    String trecho = temBusca ? busca.trim() : null;
    if (somenteSemDocumento) {
      return temBusca
          ? fornecedores.findByDocumentoIsNullAndNomeContainingIgnoreCaseOrderByNomeAsc(trecho)
          : fornecedores.findByDocumentoIsNullOrderByNomeAsc();
    }
    return temBusca
        ? fornecedores.findByNomeContainingIgnoreCaseOrderByNomeAsc(trecho)
        : fornecedores.findAllByOrderByNomeAsc();
  }

  @Transactional(readOnly = true)
  public Fornecedor buscar(Long id) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    return fornecedores
        .findById(id)
        .orElseThrow(() -> new RegistroNaoEncontradoException("Fornecedor não encontrado."));
  }

  /** Histórico de revisões do Envers, da mais recente para a mais antiga. */
  @Transactional(readOnly = true)
  public List<HistoricoFornecedor> historico(Long id) {
    buscar(id);
    return historicoEnvers.listar(Fornecedor.class, id).stream()
        .map(FornecedorService::paraHistorico)
        .toList();
  }

  private static HistoricoFornecedor paraHistorico(RevisaoEntidade<Fornecedor> rev) {
    Fornecedor f = rev.estado();
    String categoria = f.getCategoriaPadrao() == null ? null : f.getCategoriaPadrao().getNome();
    return new HistoricoFornecedor(
        rev.numero(),
        rev.momento(),
        rev.autor(),
        rev.acao(),
        f.getNome(),
        f.getDocumento(),
        f.getTipo(),
        categoria,
        f.getChavePix(),
        f.getSituacao());
  }

  /** Quem lança propõe (PENDENTE); o FINANCEIRO cadastra já com a situação escolhida. */
  @Transactional
  public Fornecedor criar(FornecedorDados dados) {
    SituacaoFornecedor situacao;
    if (verificador.pode(Acao.EDITAR_CADASTROS)) {
      situacao = dados.situacao() == null ? SituacaoFornecedor.ATIVO : dados.situacao();
    } else {
      verificador.exigirAcao(Acao.PROPOR_FORNECEDOR);
      situacao = SituacaoFornecedor.PENDENTE;
    }
    validar(dados, null);
    return fornecedores.save(Fornecedor.novo(dados, categoriaPadrao(dados), situacao));
  }

  @Transactional
  public Fornecedor alterar(Long id, FornecedorDados dados) {
    verificador.exigirAcao(Acao.EDITAR_CADASTROS);
    Fornecedor fornecedor = buscar(id);
    validar(dados, id);
    if (dados.situacao() == null) {
      throw new CampoInvalidoException("situacao", "Escolha a situação do fornecedor.");
    }
    fornecedor.alterar(dados, categoriaPadrao(dados), dados.situacao());
    return fornecedor;
  }

  private void validar(FornecedorDados dados, Long idAtual) {
    if (!Documentos.valido(dados.documento())) {
      throw new CampoInvalidoException("documento", "CPF ou CNPJ inválido.");
    }
    String nome = dados.nome().trim();
    boolean duplicado =
        idAtual == null
            ? fornecedores.existsByNomeIgnoreCase(nome)
            : fornecedores.existsByNomeIgnoreCaseAndIdNot(nome, idAtual);
    if (duplicado) {
      throw new CampoInvalidoException("nome", "Já existe um fornecedor com este nome.");
    }
  }

  private Categoria categoriaPadrao(FornecedorDados dados) {
    if (dados.categoriaPadraoId() == null) {
      return null;
    }
    return categorias
        .findById(dados.categoriaPadraoId())
        .orElseThrow(() ->
            new CampoInvalidoException("categoriaPadraoId", "Escolha uma categoria existente."));
  }
}
