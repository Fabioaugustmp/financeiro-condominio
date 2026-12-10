package br.com.condominio.financeiro.extrato;

import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.comum.lista.BuscaTexto;
import br.com.condominio.financeiro.comum.lista.ConsultaLista;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtual;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Serviço de importação de extratos bancários OFX (FIN-050). Restrito ao perfil {@code FINANCEIRO}.
 * Associa a conta automaticamente pelo {@code ACCTID} (ou escolha manual), grava lançamentos de
 * forma idempotente por {@code conta + FITID}, preserva o arquivo original e registra o saldo final
 * informado pelo banco.
 */
@Service
public class ImportacaoExtratoService {

  private final OfxParser parser;
  private final ArmazenamentoExtrato armazenamento;
  private final ImportacaoExtratoRepository importacoes;
  private final LancamentoExtratoRepository lancamentos;
  private final ContaRepository contas;
  private final UsuarioRepository usuarios;
  private final UsuarioAtual usuarioAtual;
  private final VerificadorPerfil verificador;
  private final Clock clock;

  public ImportacaoExtratoService(
      OfxParser parser,
      ArmazenamentoExtrato armazenamento,
      ImportacaoExtratoRepository importacoes,
      LancamentoExtratoRepository lancamentos,
      ContaRepository contas,
      UsuarioRepository usuarios,
      UsuarioAtual usuarioAtual,
      VerificadorPerfil verificador,
      Clock clock) {
    this.parser = parser;
    this.armazenamento = armazenamento;
    this.importacoes = importacoes;
    this.lancamentos = lancamentos;
    this.contas = contas;
    this.usuarios = usuarios;
    this.usuarioAtual = usuarioAtual;
    this.verificador = verificador;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public Page<ImportacaoExtrato> pesquisarImportacoes(
      FiltroImportacoes filtro, ConsultaLista consulta) {
    verificador.exigirAcao(Acao.IMPORTAR_EXTRATO);
    Specification<ImportacaoExtrato> spec =
        (root, query, cb) -> {
          List<Predicate> predicados = new ArrayList<>();
          if (filtro.contaId() != null) {
            predicados.add(cb.equal(root.get("conta").get("id"), filtro.contaId()));
          }
          Predicate busca = BuscaTexto.contem(cb, filtro.busca(), root.<String>get("arquivoNome"));
          if (busca != null) {
            predicados.add(busca);
          }
          return cb.and(predicados.toArray(new Predicate[0]));
        };
    return consulta.executar(p -> importacoes.findAll(spec, p));
  }

  @Transactional(readOnly = true)
  public List<ImportacaoExtrato> listarImportacoes() {
    verificador.exigirAcao(Acao.IMPORTAR_EXTRATO);
    return importacoes.findTodasRecentes();
  }

  @Transactional(readOnly = true)
  public List<Conta> listarContas() {
    verificador.exigirAcao(Acao.IMPORTAR_EXTRATO);
    return contas.findAllByOrderByNomeAsc();
  }

  @Transactional
  public ResumoImportacaoExtrato importar(String nomeArquivo, byte[] bytes, Long contaManualId) {
    verificador.exigirAcao(Acao.IMPORTAR_EXTRATO);
    ArmazenamentoExtrato.ArquivoOfxGuardado guardado = armazenamento.salvar(nomeArquivo, bytes);

    OfxExtrato ofx;
    try {
      ofx = parser.parse(bytes);
    } catch (OfxInvalidoException e) {
      throw new CampoInvalidoException("arquivo", e.getMessage());
    }

    Conta conta = resolverConta(ofx.acctId(), contaManualId);
    OffsetDateTime agora = OffsetDateTime.now(clock);
    Usuario autor = usuarioImportador();

    // Conta quantos são novos (também evita FITID repetido dentro do próprio arquivo).
    Set<String> fitidsNoArquivo = new HashSet<>();
    List<OfxTransacao> novas =
        ofx.transacoes().stream()
            .filter(t -> fitidsNoArquivo.add(t.fitid().trim()))
            .filter(t -> !lancamentos.existsByContaIdAndFitid(conta.getId(), t.fitid().trim()))
            .toList();

    ImportacaoExtrato registro =
        importacoes.save(
            ImportacaoExtrato.registrar(
                conta,
                guardado.nomeOriginal(),
                guardado.chave(),
                guardado.sha256(),
                ofx,
                novas.size(),
                agora,
                autor));

    for (OfxTransacao trn : novas) {
      lancamentos.save(
          LancamentoExtrato.novo(conta, registro, trn, guardado.nomeOriginal(), agora));
    }

    int total = ofx.transacoes().size();
    return new ResumoImportacaoExtrato(registro, total, novas.size(), total - novas.size());
  }

  private Conta resolverConta(String acctId, Long contaManualId) {
    if (contaManualId != null) {
      return contas
          .findById(contaManualId)
          .orElseThrow(() -> new CampoInvalidoException("contaId", "Conta não encontrada."));
    }
    if (acctId != null && !acctId.isBlank()) {
      Optional<Conta> encontrada = buscarPorAcctId(acctId);
      if (encontrada.isPresent()) {
        return encontrada.get();
      }
    }
    throw new CampoInvalidoException(
        "contaId",
        "Não foi possível identificar a conta pelo ACCTID '"
            + (acctId == null ? "" : acctId)
            + "'. Escolha a conta manualmente.");
  }

  private Optional<Conta> buscarPorAcctId(String acctId) {
    String alvo = normalizarConta(acctId);
    if (alvo.isEmpty()) {
      return Optional.empty();
    }
    for (Conta c : contas.findAllByOrderByNomeAsc()) {
      String numero = normalizarConta(c.getNumero());
      if (!numero.isEmpty()
          && (numero.equals(alvo) || numero.endsWith(alvo) || alvo.endsWith(numero))) {
        return Optional.of(c);
      }
    }
    return Optional.empty();
  }

  private static String normalizarConta(String texto) {
    if (texto == null) {
      return "";
    }
    String alfanum = texto.replaceAll("[^0-9A-Za-z]", "").replaceFirst("^0+", "");
    return alfanum;
  }

  private Usuario usuarioImportador() {
    Usuario atual = usuarioAtual.obter();
    if (atual.getId() != null) {
      return usuarios.getReferenceById(atual.getId());
    }
    return usuarios.findByEmail(atual.getEmail()).orElse(null);
  }
}
