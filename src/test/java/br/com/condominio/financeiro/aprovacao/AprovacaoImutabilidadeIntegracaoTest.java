package br.com.condominio.financeiro.aprovacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorDados;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.SituacaoFornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.TipoFornecedor;
import br.com.condominio.financeiro.despesa.AnexoComprovante;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaDados;
import br.com.condominio.financeiro.despesa.DespesaService;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.TipoComprovante;
import br.com.condominio.financeiro.despesa.TipoGasto;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes da FIN-039: entidade {@link Aprovacao} somente inserção; {@code UPDATE} e {@code DELETE}
 * falham diretamente no PostgreSQL.
 */
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class AprovacaoImutabilidadeIntegracaoTest extends IntegracaoTest {

  private static final byte[] PDF = "%PDF-1.4\n% fin039\n".getBytes(StandardCharsets.US_ASCII);

  @Autowired AprovacaoRepository aprovacoes;
  @Autowired DespesaService despesaService;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired JdbcTemplate jdbc;

  @PersistenceContext EntityManager em;

  private Usuario financeiro;
  private Despesa despesa;

  @BeforeEach
  void preparar() {
    Usuario lancador =
        usuarios.save(Usuario.novo("lanc-039@condominio.com", "Lançador", Perfil.LANCADOR));
    financeiro =
        usuarios.save(Usuario.novo("fin-039@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    usuarioAtual.definir(lancador);

    Categoria categoria =
        categorias.save(Categoria.nova("Categoria FIN039", GrupoCategoria.MANUTENCAO, false));
    Fornecedor fornecedor =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Fornecedor FIN039 LTDA",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    categoria.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                categoria,
                SituacaoFornecedor.ATIVO));

    despesa =
        despesaService.lancar(
            new DespesaDados(
                fornecedor.getId(),
                categoria.getId(),
                null,
                "Serviço de teste FIN039",
                LocalDate.of(2026, 10, 1),
                "NF-039",
                LocalDate.of(2026, 10, 2),
                1,
                1,
                LocalDate.of(2026, 10, 15),
                null,
                FormaPagamento.PIX,
                null,
                OrigemRecurso.PREVISAO_ORCAMENTARIA,
                new BigDecimal("800.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                TipoGasto.EVENTUAL,
                null,
                List.of(
                    new AnexoComprovante(
                        TipoComprovante.NF, new ArquivoEnviado("nf.pdf", PDF), null))));
  }

  @Test
  void updateEDeleteNaTabelaAprovacaoFalhamNoBanco() {
    Aprovacao salva =
        aprovacoes.saveAndFlush(
            Aprovacao.aprovada(
                despesa,
                financeiro,
                Perfil.FINANCEIRO,
                OffsetDateTime.of(2026, 10, 15, 14, 0, 0, 0, ZoneOffset.ofHours(-3))));

    assertThat(aprovacoes.findDetalhadasPorDespesa(despesa.getId())).hasSize(1);

    assertThatThrownBy(() ->
            jdbc.update("UPDATE aprovacao SET motivo = 'tentativa' WHERE id = ?", salva.getId()))
        .isInstanceOf(DataAccessException.class);

    assertThatThrownBy(() -> jdbc.update("DELETE FROM aprovacao WHERE id = ?", salva.getId()))
        .isInstanceOf(DataAccessException.class);
  }

  @Test
  void recusaSemMotivoEhBloqueadaPeloCheckDoBanco() {
    assertThatThrownBy(
            () -> {
              aprovacoes.saveAndFlush(
                  Aprovacao.recusada(
                      despesa,
                      financeiro,
                      Perfil.FINANCEIRO,
                      "   ",
                      OffsetDateTime.of(2026, 10, 15, 14, 0, 0, 0, ZoneOffset.ofHours(-3))));
              em.flush();
            })
        .isInstanceOf(DataAccessException.class);
  }
}
