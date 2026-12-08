package br.com.condominio.financeiro.aprovacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.cadastro.alcada.Alcada;
import br.com.condominio.financeiro.cadastro.alcada.AlcadaRepository;
import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorDados;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.SituacaoFornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.TipoFornecedor;
import br.com.condominio.financeiro.comum.AcessoNegadoException;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.despesa.AnexoComprovante;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaDados;
import br.com.condominio.financeiro.despesa.DespesaService;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.StatusDespesa;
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
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** Testes das regras de aprovação e recusa da FIN-040. */
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class AprovacaoServiceTest extends IntegracaoTest {

  private static final byte[] PDF = "%PDF-1.4\n% fin040\n".getBytes(StandardCharsets.US_ASCII);

  @Autowired AprovacaoService servico;
  @Autowired DespesaService despesaService;
  @Autowired AlcadaRepository alcadas;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired JdbcTemplate jdbc;

  @PersistenceContext EntityManager em;

  private Usuario lancador;
  private Usuario financeiro1;
  private Usuario financeiro2;
  private Usuario sindico;
  private Usuario revisor;
  private Categoria categoria;
  private Fornecedor fornecedorAtivo;
  private Fornecedor fornecedorPendente;

  @BeforeEach
  void preparar() {
    jdbc.execute("DELETE FROM alcada");
    alcadas.save(
        Alcada.nova(
            new BigDecimal("2000.00"),
            new BigDecimal("20000.00"),
            LocalDate.of(2025, 1, 1),
            null,
            null));

    lancador = usuarios.save(Usuario.novo("lanc-040@condominio.com", "Lançador", Perfil.LANCADOR));
    financeiro1 =
        usuarios.save(Usuario.novo("fin1-040@condominio.com", "Financeiro 1", Perfil.FINANCEIRO));
    financeiro2 =
        usuarios.save(Usuario.novo("fin2-040@condominio.com", "Financeiro 2", Perfil.FINANCEIRO));
    sindico = usuarios.save(Usuario.novo("sind-040@condominio.com", "Síndico", Perfil.SINDICO));
    revisor = usuarios.save(Usuario.novo("rev-040@condominio.com", "Revisor", Perfil.REVISOR));

    categoria =
        categorias.save(Categoria.nova("Categoria FIN040", GrupoCategoria.MANUTENCAO, false));
    fornecedorAtivo =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Fornecedor Ativo FIN040",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    categoria.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                categoria,
                SituacaoFornecedor.ATIVO));
    fornecedorPendente =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Fornecedor Pendente FIN040",
                    null,
                    TipoFornecedor.PJ,
                    categoria.getId(),
                    null,
                    SituacaoFornecedor.PENDENTE),
                categoria,
                SituacaoFornecedor.PENDENTE));
  }

  @Test
  void ateLimiteUmaAprovacaoBastaUmaAprovacaoParaAprovar() {
    Despesa despesa = lancar("NF-040-1", new BigDecimal("2000.00"), fornecedorAtivo, false);

    usuarioAtual.definir(financeiro1);
    ResultadoAprovacao res = servico.aprovar(despesa.getId());

    assertThat(res.aprovacoesExigidas()).isEqualTo(1);
    assertThat(res.aprovacoesObtidas()).isEqualTo(1);
    assertThat(res.totalmenteAprovada()).isTrue();
    assertThat(despesaService.buscar(despesa.getId()).getStatus())
        .isEqualTo(StatusDespesa.APROVADA);
    assertThat(servico.listarPorDespesa(despesa.getId())).hasSize(1);
  }

  @Test
  void acimaDoLimiteExigeUmaDoFinanceiroEOutraDoSindico() {
    Despesa despesa = lancar("NF-040-2", new BigDecimal("2000.01"), fornecedorAtivo, false);

    usuarioAtual.definir(financeiro1);
    ResultadoAprovacao primeira = servico.aprovar(despesa.getId());
    assertThat(primeira.aprovacoesExigidas()).isEqualTo(2);
    assertThat(primeira.aprovacoesObtidas()).isEqualTo(1);
    assertThat(primeira.totalmenteAprovada()).isFalse();
    assertThat(despesaService.buscar(despesa.getId()).getStatus()).isEqualTo(StatusDespesa.LANCADA);

    // Mesmo usuário não aprova duas vezes.
    assertThatThrownBy(() -> servico.aprovar(despesa.getId()))
        .isInstanceOf(CampoInvalidoException.class)
        .hasMessageContaining("já aprovou");

    // Outro usuário com o mesmo perfil FINANCEIRO também não completa a 2ª aprovação.
    usuarioAtual.definir(financeiro2);
    assertThatThrownBy(() -> servico.aprovar(despesa.getId()))
        .isInstanceOf(CampoInvalidoException.class)
        .hasMessageContaining("outro perfil");

    // SÍNDICO dá a 2ª aprovação e muda o status para APROVADA.
    usuarioAtual.definir(sindico);
    ResultadoAprovacao segunda = servico.aprovar(despesa.getId());
    assertThat(segunda.aprovacoesObtidas()).isEqualTo(2);
    assertThat(segunda.totalmenteAprovada()).isTrue();
    assertThat(despesaService.buscar(despesa.getId()).getStatus())
        .isEqualTo(StatusDespesa.APROVADA);
  }

  @Test
  void acimaDoLimiteAssembleiaExigeComprovanteTipoAta() {
    Despesa semAta = lancar("NF-040-3", new BigDecimal("25000.00"), fornecedorAtivo, false);
    usuarioAtual.definir(financeiro1);

    assertThatThrownBy(() -> servico.aprovar(semAta.getId()))
        .isInstanceOf(CampoInvalidoException.class)
        .hasMessageContaining("Ata");

    Despesa comAta = lancar("NF-040-4", new BigDecimal("25000.00"), fornecedorAtivo, true);
    usuarioAtual.definir(financeiro1);
    ResultadoAprovacao r1 = servico.aprovar(comAta.getId());
    assertThat(r1.aprovacoesObtidas()).isEqualTo(1);

    usuarioAtual.definir(sindico);
    ResultadoAprovacao r2 = servico.aprovar(comAta.getId());
    assertThat(r2.totalmenteAprovada()).isTrue();
  }

  @Test
  void bloqueiaFornecedorPendenteAutorIgualAoLancadorEPerfisSemPermissao() {
    Despesa pendente = lancar("NF-040-5", new BigDecimal("500.00"), fornecedorPendente, false);
    usuarioAtual.definir(financeiro1);
    assertThatThrownBy(() -> servico.aprovar(pendente.getId()))
        .isInstanceOf(CampoInvalidoException.class)
        .hasMessageContaining("fornecedor");

    Despesa normal = lancar("NF-040-6", new BigDecimal("500.00"), fornecedorAtivo, false);
    // Simula despesa lançada pelo mesmo usuário FINANCEIRO (ex.: troca de perfil posterior).
    em.flush();
    jdbc.update(
        "UPDATE despesa SET lancado_por_id = ? WHERE id = ?", financeiro1.getId(), normal.getId());
    em.clear();

    usuarioAtual.definir(financeiro1);
    assertThatThrownBy(() -> servico.aprovar(normal.getId()))
        .isInstanceOf(CampoInvalidoException.class)
        .hasMessageContaining("Quem lançou");

    usuarioAtual.definir(lancador);
    assertThatThrownBy(() -> servico.aprovar(normal.getId()))
        .isInstanceOf(AcessoNegadoException.class);

    usuarioAtual.definir(revisor);
    assertThatThrownBy(() -> servico.aprovar(normal.getId()))
        .isInstanceOf(AcessoNegadoException.class);
  }

  @Test
  void recusaExigeMotivoEMudaStatusParaRecusada() {
    Despesa despesa = lancar("NF-040-7", new BigDecimal("900.00"), fornecedorAtivo, false);
    usuarioAtual.definir(financeiro1);

    assertThatThrownBy(() -> servico.recusar(despesa.getId(), "   "))
        .isInstanceOf(CampoInvalidoException.class)
        .hasMessageContaining("motivo");

    Aprovacao recusa = servico.recusar(despesa.getId(), "Nota fiscal sem assinatura do zelador.");
    assertThat(recusa.getDecisao()).isEqualTo(DecisaoAprovacao.RECUSADA);
    assertThat(recusa.getMotivo()).isEqualTo("Nota fiscal sem assinatura do zelador.");
    assertThat(despesaService.buscar(despesa.getId()).getStatus())
        .isEqualTo(StatusDespesa.RECUSADA);

    // Depois de recusada, não pode mais ser aprovada.
    usuarioAtual.definir(sindico);
    assertThatThrownBy(() -> servico.aprovar(despesa.getId()))
        .isInstanceOf(CampoInvalidoException.class)
        .hasMessageContaining("aguardando aprovação");
  }

  private Despesa lancar(String nf, BigDecimal valor, Fornecedor forn, boolean comAta) {
    usuarioAtual.definir(lancador);
    List<AnexoComprovante> anexos = new ArrayList<>();
    anexos.add(new AnexoComprovante(TipoComprovante.NF, new ArquivoEnviado("nf.pdf", PDF), null));
    if (comAta) {
      anexos.add(
          new AnexoComprovante(TipoComprovante.ATA, new ArquivoEnviado("ata.pdf", PDF), null));
    }
    return despesaService.lancar(
        new DespesaDados(
            forn.getId(),
            categoria.getId(),
            null,
            "Serviço teste " + nf,
            LocalDate.of(2026, 10, 1),
            nf,
            LocalDate.of(2026, 10, 2),
            1,
            1,
            LocalDate.of(2026, 10, 15),
            null,
            FormaPagamento.PIX,
            null,
            OrigemRecurso.PREVISAO_ORCAMENTARIA,
            valor,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            TipoGasto.EVENTUAL,
            null,
            anexos));
  }
}
