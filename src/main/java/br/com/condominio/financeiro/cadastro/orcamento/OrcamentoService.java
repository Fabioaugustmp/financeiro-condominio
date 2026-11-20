package br.com.condominio.financeiro.cadastro.orcamento;

import br.com.condominio.financeiro.armazenamento.ArmazenamentoArquivos;
import br.com.condominio.financeiro.armazenamento.ArquivoArmazenado;
import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.armazenamento.ArquivoInvalidoException;
import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Orçamento previsto: grade de 12 meses por categoria, com a ata do ano. Só o FINANCEIRO edita. */
@Service
public class OrcamentoService {

  private final OrcamentoRepository orcamentos;
  private final OrcamentoAtaRepository atas;
  private final CategoriaRepository categorias;
  private final ArmazenamentoArquivos armazenamento;
  private final VerificadorPerfil verificador;

  public OrcamentoService(
      OrcamentoRepository orcamentos,
      OrcamentoAtaRepository atas,
      CategoriaRepository categorias,
      ArmazenamentoArquivos armazenamento,
      VerificadorPerfil verificador) {
    this.orcamentos = orcamentos;
    this.atas = atas;
    this.categorias = categorias;
    this.armazenamento = armazenamento;
    this.verificador = verificador;
  }

  /** Valores de uma categoria no ano, por mês (1 a 12); meses sem valor ficam fora do mapa. */
  @Transactional(readOnly = true)
  public Map<Integer, BigDecimal> valoresDoAno(int ano, Long categoriaId) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    Map<Integer, BigDecimal> valores = new java.util.HashMap<>();
    for (Orcamento o : orcamentos.findByAnoAndCategoriaIdOrderByMesAsc(ano, categoriaId)) {
      valores.put(o.getMes(), o.getValorPrevisto());
    }
    return valores;
  }

  @Transactional(readOnly = true)
  public Optional<OrcamentoAta> ata(int ano) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    return atas.findById(ano);
  }

  /**
   * Cria um mês que ainda não existe. Se já existe para ano, categoria e mês, recusa com erro
   * amigável em vez de estourar a constraint do banco.
   */
  @Transactional
  public Orcamento criar(int ano, Long categoriaId, int mes, BigDecimal valor) {
    verificador.exigirAcao(Acao.EDITAR_CADASTROS);
    if (orcamentos.findByAnoAndCategoriaIdAndMes(ano, categoriaId, mes).isPresent()) {
      throw new CampoInvalidoException(
          "valor", "Já existe orçamento para esta categoria neste mês. Altere o valor existente.");
    }
    return orcamentos.save(Orcamento.novo(ano, categoria(categoriaId), mes, valor));
  }

  /**
   * Grava a grade de uma categoria: cria os meses que não existem e atualiza os que existem. Campo
   * vazio (ausente do mapa) não muda o mês. Nunca apaga.
   */
  @Transactional
  public void salvarGrade(int ano, Long categoriaId, Map<Integer, BigDecimal> valores) {
    verificador.exigirAcao(Acao.EDITAR_CADASTROS);
    for (Map.Entry<Integer, BigDecimal> entrada : valores.entrySet()) {
      int mes = entrada.getKey();
      BigDecimal valor = entrada.getValue();
      if (mes < 1 || mes > 12) {
        throw new CampoInvalidoException("mes", "O mês deve estar entre 1 e 12.");
      }
      if (valor == null) {
        continue;
      }
      if (valor.signum() < 0) {
        throw new CampoInvalidoException("valor", "O valor previsto não pode ser negativo.");
      }
      Optional<Orcamento> existente =
          orcamentos.findByAnoAndCategoriaIdAndMes(ano, categoriaId, mes);
      if (existente.isPresent()) {
        existente.get().alterarValor(valor);
      } else {
        orcamentos.save(Orcamento.novo(ano, categoria(categoriaId), mes, valor));
      }
    }
  }

  /** Anexa a ata do ano. Substitui a ata anterior do mesmo ano (o histórico fica no Envers). */
  @Transactional
  public void anexarAta(int ano, ArquivoEnviado arquivo) {
    verificador.exigirAcao(Acao.EDITAR_CADASTROS);
    ArquivoArmazenado guardado;
    try {
      guardado = armazenamento.salvar(arquivo);
    } catch (ArquivoInvalidoException e) {
      throw new CampoInvalidoException("ata", e.getMessage());
    }
    Optional<OrcamentoAta> atual = atas.findById(ano);
    if (atual.isPresent()) {
      atual.get().trocarArquivo(guardado.chave(), guardado.nomeOriginal());
    } else {
      atas.save(new OrcamentoAta(ano, guardado.chave(), guardado.nomeOriginal()));
    }
  }

  private Categoria categoria(Long categoriaId) {
    return categorias
        .findById(categoriaId)
        .orElseThrow(
            () -> new CampoInvalidoException("categoria", "Escolha uma categoria existente."));
  }
}
