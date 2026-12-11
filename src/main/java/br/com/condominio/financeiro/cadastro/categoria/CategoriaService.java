package br.com.condominio.financeiro.cadastro.categoria;

import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.comum.RegistroNaoEncontradoException;
import br.com.condominio.financeiro.comum.lista.BuscaTexto;
import br.com.condominio.financeiro.comum.lista.ConsultaLista;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cadastro de categorias. Leitura para todos; edição só para o FINANCEIRO. */
@Service
public class CategoriaService {

  private final CategoriaRepository categorias;
  private final VerificadorPerfil verificador;

  public CategoriaService(CategoriaRepository categorias, VerificadorPerfil verificador) {
    this.categorias = categorias;
    this.verificador = verificador;
  }

  @Transactional(readOnly = true)
  public Page<Categoria> pesquisar(FiltroCategorias filtro, ConsultaLista consulta) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    Specification<Categoria> spec =
        (root, query, cb) -> {
          List<Predicate> predicados = new ArrayList<>();
          if (filtro.grupo() != null) {
            predicados.add(cb.equal(root.get("grupo"), filtro.grupo()));
          }
          String situacao = filtro.situacaoValida();
          if (situacao != null) {
            predicados.add(cb.equal(root.get("ativa"), FiltroCategorias.ATIVAS.equals(situacao)));
          }
          Predicate busca = BuscaTexto.contem(cb, filtro.busca(), root.<String>get("nome"));
          if (busca != null) {
            predicados.add(busca);
          }
          return cb.and(predicados.toArray(new Predicate[0]));
        };
    return consulta.executar(p -> categorias.findAll(spec, p));
  }

  @Transactional(readOnly = true)
  public List<Categoria> listar(String busca) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    if (busca == null || busca.isBlank()) {
      return categorias.findAllByOrderByNomeAsc();
    }
    return categorias.findByNomeContainingIgnoreCaseOrderByNomeAsc(busca.trim());
  }

  @Transactional(readOnly = true)
  public Categoria buscar(Long id) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    return categorias
        .findById(id)
        .orElseThrow(() -> new RegistroNaoEncontradoException("Categoria não encontrada."));
  }

  @Transactional
  public Categoria criar(CategoriaDados dados) {
    verificador.exigirAcao(Acao.EDITAR_CADASTROS);
    validarNomeUnico(dados.nome(), null);
    return categorias.save(
        Categoria.nova(dados.nome(), dados.grupo(), dados.permiteFundoReserva()));
  }

  @Transactional
  public Categoria alterar(Long id, CategoriaDados dados) {
    verificador.exigirAcao(Acao.EDITAR_CADASTROS);
    Categoria categoria = buscar(id);
    validarNomeUnico(dados.nome(), id);
    categoria.alterar(dados.nome(), dados.grupo(), dados.permiteFundoReserva(), dados.ativa());
    return categoria;
  }

  private void validarNomeUnico(String nome, Long idAtual) {
    boolean existe =
        idAtual == null
            ? categorias.existsByNomeIgnoreCase(nome.trim())
            : categorias.existsByNomeIgnoreCaseAndIdNot(nome.trim(), idAtual);
    if (existe) {
      throw new CampoInvalidoException("nome", "Já existe uma categoria com este nome.");
    }
  }
}
