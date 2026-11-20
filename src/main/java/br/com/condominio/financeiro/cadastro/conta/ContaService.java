package br.com.condominio.financeiro.cadastro.conta;

import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.comum.RegistroNaoEncontradoException;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import java.util.List;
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
