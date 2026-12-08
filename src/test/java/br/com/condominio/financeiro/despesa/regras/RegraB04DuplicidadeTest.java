package br.com.condominio.financeiro.despesa.regras;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.condominio.financeiro.IntegracaoTest;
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
import br.com.condominio.financeiro.despesa.DespesaRepository;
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
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

/** Testes de serviço e regra da FIN-026 (B04: duplicidade de NF). */
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class RegraB04DuplicidadeTest extends IntegracaoTest {

  @Autowired DespesaService servico;
  @Autowired DespesaRepository despesas;
  @Autowired RegraB04Duplicidade b04;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;

  private Fornecedor fornecedorA;
  private Fornecedor fornecedorB;
  private Categoria categoria;

  @BeforeEach
  void prepararBase() {
    Usuario lancador =
        usuarios.save(Usuario.novo("lanc-b04@condominio.com", "Lançador B04", Perfil.LANCADOR));
    usuarioAtual.definir(lancador);
    categoria = categorias.save(Categoria.nova("Energia B04", GrupoCategoria.ORDINARIA, false));
    fornecedorA =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Fornecedor B04 A",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    categoria.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                categoria,
                SituacaoFornecedor.ATIVO));
    fornecedorB =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Fornecedor B04 B",
                    null,
                    TipoFornecedor.PJ,
                    categoria.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                categoria,
                SituacaoFornecedor.ATIVO));
  }

  private DespesaDados dados(
      Fornecedor fornecedor,
      String nfNumero,
      int parcela,
      int totalParcelas,
      LocalDate competencia) {
    return new DespesaDados(
        fornecedor.getId(),
        categoria.getId(),
        null,
        "Despesa B04 teste",
        competencia,
        nfNumero,
        LocalDate.of(2026, 10, 10),
        parcela,
        totalParcelas,
        LocalDate.of(2026, 10, 25),
        null,
        FormaPagamento.BOLETO,
        null,
        OrigemRecurso.SALDO_EM_CONTA,
        new BigDecimal("500.00"),
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        TipoGasto.EVENTUAL,
        null,
        List.of(
            AnexoComprovante.deUrlExterna(
                TipoComprovante.NF, "https://drive.google.com/open?id=b04-nf")));
  }

  @Test
  void servicoBloqueiaSegundaDespesaComMesmoFornecedorNfParcelaECompetencia() {
    LocalDate comp = LocalDate.of(2026, 10, 1);
    servico.lancar(dados(fornecedorA, "NF-8823", 1, 2, comp));

    assertThatThrownBy(() -> servico.lancar(dados(fornecedorA, "NF-8823", 1, 2, comp)))
        .isInstanceOfSatisfying(
            ValidacaoDespesaException.class,
            ex -> {
              assertThat(ex.getViolacoes()).extracting(ViolacaoRegra::regra).containsExactly("B04");
              assertThat(ex.mensagensPorCampo().get("nfNumero"))
                  .containsExactly(
                      "Esta NF já foi lançada para este fornecedor nesta parcela. Confira a despesa já lançada antes de salvar.");
            });
  }

  @Test
  void despesaCanceladaNaoBloqueiaNovaDespesaComMesmaChave() {
    LocalDate comp = LocalDate.of(2026, 10, 1);
    Despesa primeira = servico.lancar(dados(fornecedorA, "NF-CANC", 1, 1, comp));
    primeira.cancelar("Valor digitado errado");
    despesas.flush();

    Despesa segunda = servico.lancar(dados(fornecedorA, "NF-CANC", 1, 1, comp));

    assertThat(segunda.getId()).isNotNull();
    assertThat(segunda.getId()).isNotEqualTo(primeira.getId());
  }

  @Test
  void permiteQuandoMudaParcelaCompetenciaFornecedorOuSemNf() {
    LocalDate out = LocalDate.of(2026, 10, 1);
    LocalDate nov = LocalDate.of(2026, 11, 1);
    servico.lancar(dados(fornecedorA, "NF-100", 1, 2, out));

    // Mesma NF, mas parcela 2/2.
    assertThat(servico.lancar(dados(fornecedorA, "NF-100", 2, 2, out)).getId()).isNotNull();
    // Mesma NF e parcela, mas competência seguinte.
    assertThat(servico.lancar(dados(fornecedorA, "NF-100", 1, 2, nov)).getId()).isNotNull();
    // Mesma NF, parcela e competência, mas outro fornecedor.
    assertThat(servico.lancar(dados(fornecedorB, "NF-100", 1, 2, out)).getId()).isNotNull();
    // Sem número de NF não dispara B04.
    assertThat(servico.lancar(dados(fornecedorA, null, 1, 1, out)).getId()).isNotNull();
    assertThat(servico.lancar(dados(fornecedorA, "   ", 1, 1, out)).getId()).isNotNull();
  }

  @Test
  void edicaoDaPropriaDespesaNaoDisparaDuplicidadeENovaNaoDuplicaMigrada() {
    LocalDate comp = LocalDate.of(2026, 10, 1);
    Despesa existente = servico.lancar(dados(fornecedorA, "NF-PROPRIA", 1, 1, comp));
    despesas.flush();

    // Avaliar a própria despesa em edição (despesaId = existente.getId()) não acusa duplicidade.
    ContextoDespesa edicaoPropria =
        new ContextoDespesa(
            existente.getId(),
            existente,
            StatusDespesa.LANCADA,
            existente.getDataLancamento(),
            fornecedorA,
            categoria,
            null,
            null,
            existente.getDescricao(),
            comp,
            "NF-PROPRIA",
            existente.getNfData(),
            1,
            1,
            existente.getVencimento(),
            null,
            FormaPagamento.BOLETO,
            OrigemRecurso.SALDO_EM_CONTA,
            new BigDecimal("500.00"),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            new BigDecimal("500.00"),
            TipoGasto.EVENTUAL,
            null,
            List.of(),
            false);
    assertThat(b04.codigo()).isEqualTo("B04");
    assertThat(b04.avaliar(edicaoPropria)).isEmpty();

    // Uma despesa nova também não pode duplicar uma despesa MIGRADA.
    DespesaDados dadosMigrada = dados(fornecedorA, "NF-MIGRADA-1", 1, 1, comp);
    despesas.saveAndFlush(
        Despesa.migrada(
            "D70001",
            LocalDate.of(2025, 11, 10),
            fornecedorA,
            categoria,
            null,
            null,
            dadosMigrada,
            new BigDecimal("500.00"),
            "10/11/2025",
            null,
            new BigDecimal("500.00"),
            false));

    assertThatThrownBy(() -> servico.lancar(dados(fornecedorA, "NF-MIGRADA-1", 1, 1, comp)))
        .isInstanceOf(ValidacaoDespesaException.class);
  }
}
