package br.com.condominio.financeiro.cadastro.conta;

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

/** Cadastro de contas. Leitura para todos; edição só para o FINANCEIRO. */
@Service
public class ContaService {

  private final ContaRepository contas;
  private final VerificadorPerfil verificador;

  public ContaService(ContaRepository contas, VerificadorPerfil verificador) {
    this.contas = contas;
    this.verificador = verificador;
  }

  /** Lista paginada no banco com busca, filtro de tipo e ordenação (FIN-101). */
  @Transactional(readOnly = true)
  public Page<Conta> pesquisar(FiltroContas filtro, ConsultaLista consulta) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    Specification<Conta> spec =
        (root, query, cb) -> {
          List<Predicate> predicados = new ArrayList<>();
          if (filtro.tipo() != null) {
            predicados.add(cb.equal(root.get("tipo"), filtro.tipo()));
          }
          Predicate busca =
              BuscaTexto.contem(
                  cb,
                  filtro.busca(),
                  root.<String>get("nome"),
                  root.<String>get("banco"),
                  root.<String>get("numero"));
          if (busca != null) {
            predicados.add(busca);
          }
          return cb.and(predicados.toArray(new Predicate[0]));
        };
    return consulta.executar(p -> contas.findAll(spec, p));
  }

  @Transactional(readOnly = true)
  public List<Conta> listar() {
    verificador.exigirAcao(Acao.VISUALIZAR);
    return contas.findAllByOrderByNomeAsc();
  }

  @Transactional(readOnly = true)
  public Conta buscar(Long id) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    return contas
        .findById(id)
        .orElseThrow(() -> new RegistroNaoEncontradoException("Conta não encontrada."));
  }

  @Transactional
  public Conta criar(ContaDados dados) {
    verificador.exigirAcao(Acao.EDITAR_CADASTROS);
    validarNomeUnico(dados.nome(), null);
    return contas.save(Conta.nova(dados));
  }

  @Transactional
  public Conta alterar(Long id, ContaDados dados) {
    verificador.exigirAcao(Acao.EDITAR_CADASTROS);
    Conta conta = buscar(id);
    validarNomeUnico(dados.nome(), id);
    conta.alterar(dados);
    return conta;
  }

  private void validarNomeUnico(String nome, Long idAtual) {
    boolean existe =
        idAtual == null
            ? contas.existsByNomeIgnoreCase(nome.trim())
            : contas.existsByNomeIgnoreCaseAndIdNot(nome.trim(), idAtual);
    if (existe) {
      throw new CampoInvalidoException("nome", "Já existe uma conta com este nome.");
    }
  }
}
