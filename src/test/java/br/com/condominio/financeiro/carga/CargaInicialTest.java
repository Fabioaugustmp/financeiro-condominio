package br.com.condominio.financeiro.carga;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.cadastro.alcada.Alcada;
import br.com.condominio.financeiro.cadastro.alcada.AlcadaRepository;
import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.cadastro.conta.TipoConta;
import br.com.condominio.financeiro.cadastro.contrato.Contrato;
import br.com.condominio.financeiro.cadastro.contrato.ContratoRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.TipoFornecedor;
import br.com.condominio.financeiro.comum.RevisaoAuditoria;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.hibernate.envers.AuditReaderFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Testes da carga inicial (FIN-021): valida as contagens reais de {@code dados/}, idempotência,
 * tratamento de erros em linhas inválidas e commit com Envers fora de requisição HTTP.
 */
class CargaInicialTest extends IntegracaoTest {

  @Autowired List<ImportadorCarga> importadores;
  @Autowired CategoriaRepository categorias;
  @Autowired FornecedorRepository fornecedores;
  @Autowired ContratoRepository contratos;
  @Autowired AlcadaRepository alcadas;
  @Autowired ContaRepository contas;
  @Autowired JdbcTemplate jdbc;
  @Autowired TransactionTemplate transacao;

  @PersistenceContext EntityManager em;

  @Test
  @Transactional
  void importaTodosOsCadastrosDeDadosSemDuplicarNaSegundaVez() {
    assumeTrue(
        Files.exists(Path.of("dados", "categorias.csv"))
            && Files.exists(Path.of("dados", "fornecedores.csv"))
            && Files.exists(Path.of("dados", "contratos.csv"))
            && Files.exists(Path.of("dados", "alcadas.csv")),
        "dados/ não está no disco (ele fica fora do Git).");

    limparCadastrosNaTransacao();

    assertThat(importadores)
        .extracting(ImportadorCarga::nome)
        .containsExactly(
            "categorias",
            "fornecedores",
            "contratos",
            "alcadas",
            "contas",
            "despesas",
            "transferencias_migradas");

    Map<String, ResumoImportacao> primeira = executarTodos();
    Map<String, ResumoImportacao> segunda = executarTodos();

    assertThat(primeira.get("categorias").criados()).isEqualTo(29);
    assertThat(primeira.get("categorias").erros()).isEmpty();

    assertThat(primeira.get("fornecedores").criados()).isEqualTo(52);
    assertThat(primeira.get("fornecedores").erros()).hasSize(1);
    assertThat(primeira.get("fornecedores").erros().get(0)).contains("00.421.981/0001-00");

    assertThat(primeira.get("contratos").criados()).isEqualTo(10);
    assertThat(primeira.get("contratos").erros()).isEmpty();

    assertThat(primeira.get("alcadas").criados()).isEqualTo(1);
    assertThat(primeira.get("alcadas").erros()).isEmpty();

    assertThat(primeira.get("contas").criados()).isEqualTo(3);
    assertThat(primeira.get("contas").erros()).isEmpty();

    assertThat(primeira.get("despesas").criados()).isEqualTo(553);
    assertThat(primeira.get("despesas").erros()).isEmpty();

    assertThat(primeira.get("transferencias_migradas").criados()).isEqualTo(18);
    assertThat(primeira.get("transferencias_migradas").erros()).isEmpty();

    // Segunda execução não duplica nada.
    assertThat(segunda.get("categorias")).isEqualTo(new ResumoImportacao(0, 29, List.of()));
    assertThat(segunda.get("fornecedores")).isEqualTo(new ResumoImportacao(0, 52, List.of()));
    assertThat(segunda.get("contratos")).isEqualTo(new ResumoImportacao(0, 10, List.of()));
    assertThat(segunda.get("alcadas")).isEqualTo(new ResumoImportacao(0, 1, List.of()));
    assertThat(segunda.get("contas")).isEqualTo(new ResumoImportacao(0, 3, List.of()));
    assertThat(segunda.get("despesas")).isEqualTo(new ResumoImportacao(0, 553, List.of()));
    assertThat(segunda.get("transferencias_migradas"))
        .isEqualTo(new ResumoImportacao(0, 18, List.of()));

    // Confere detalhes importantes dos dados reais.
    Fornecedor adVisual =
        fornecedores.findByNomeIgnoreCase("AD Comunicação Visual LTDA ME").orElseThrow();
    assertThat(adVisual.getDocumento()).isNull();
    assertThat(adVisual.getGrafiasAntigas()).contains("AD COMUNICACAO VISUAL");

    Fornecedor guardia =
        fornecedores.findByNomeIgnoreCase("Guardia Administração e Serviços").orElseThrow();
    assertThat(guardia.getDocumento()).isEqualTo("97458533000153");

    Fornecedor mercadoPago =
        fornecedores.findByNomeIgnoreCase("Conta Mercado Pago do condomínio").orElseThrow();
    assertThat(mercadoPago.getTipo()).isEqualTo(TipoFornecedor.INTERNO);

    Fornecedor morador =
        fornecedores.findByNomeIgnoreCase("Morador (reembolso de reserva)").orElseThrow();
    assertThat(morador.getTipo()).isEqualTo(TipoFornecedor.MORADOR);

    Contrato obraCobertura =
        contratos.findAllByOrderByObjetoAsc().stream()
            .filter(c -> c.getObjeto().contains("cobertura das vagas"))
            .findFirst()
            .orElseThrow();
    assertThat(obraCobertura.isPagamentoEmPartes()).isTrue();
    assertThat(obraCobertura.getValorMensalReferencia()).isNull();
    assertThat(obraCobertura.getInicio()).isNull();
    assertThat(obraCobertura.getParcelasTotais()).isEqualTo(48);

    Alcada alcada = alcadas.findFirstByOrderByVigenteDesdeDesc().orElseThrow();
    assertThat(alcada.getLimiteUmaAprovacao()).isEqualByComparingTo("2000.00");
    assertThat(alcada.getLimiteAssembleia()).isEqualByComparingTo("20000.00");

    assertThat(contas.findAllByOrderByNomeAsc())
        .extracting(Conta::getTipo)
        .containsExactlyInAnyOrder(
            TipoConta.CORRENTE, TipoConta.APLICACAO_FUNDO_RESERVA, TipoConta.CARTEIRA_DIGITAL);
  }

  @Test
  @Transactional
  void registraErrosEmLinhasInvalidasSemInterromperAsDemais(@TempDir Path pasta)
      throws IOException {
    limparCadastrosNaTransacao();

    Files.writeString(
        pasta.resolve("categorias.csv"),
        """
        Categoria,Grupo,Pode usar fundo de reserva
        Energia elétrica,Ordinária,Não
        Categoria estranha,GrupoInvalido,Não
        """,
        StandardCharsets.UTF_8);

    Files.writeString(
        pasta.resolve("fornecedores.csv"),
        """
        ID,Nome padronizado,CNPJ/CPF,Tipo,Categoria padrão,Grafias encontradas na planilha anterior,Ativo
        F1,Fornecedor Valido,97.458.533/0001-53,PJ,Energia elétrica,ANTIGO,Sim
        F2,Fornecedor Doc Ruim,11.111.111/1111-11,Interno,Energia elétrica,,Sim
        F3,Fornecedor Tipo Ruim,,Desconhecido,Energia elétrica,,Sim
        """,
        StandardCharsets.UTF_8);

    Files.writeString(
        pasta.resolve("contratos.csv"),
        """
        ID,Fornecedor,Objeto,Categoria,Valor mensal de referência (R$),Parcelas totais,Última parcela paga,Início,Reajuste observado,Situação
        C1,Fornecedor Valido,Manutenção mensal,Energia elétrica,1200.50,12,1,01/01/2026,,Vigente
        C2,Inexistente,Sem fornecedor,Energia elétrica,100,,,01/01/2026,,Vigente
        C3,Fornecedor Valido,Valor ruim,Energia elétrica,abc,,,, ,Vigente
        """,
        StandardCharsets.UTF_8);

    Files.writeString(
        pasta.resolve("alcadas.csv"),
        """
        Regra,Valor (R$),Observação
        Até este valor: 1 aprovação,1500,
        Acima deste valor: aprovação em assembleia,15000,
        """,
        StandardCharsets.UTF_8);

    String dir = pasta.toString();
    ResumoImportacao rCat = new CargaCategorias(categorias, dir).importar();
    ResumoImportacao rForn = new CargaFornecedores(fornecedores, categorias, dir).importar();
    ResumoImportacao rCont =
        new CargaContratos(contratos, fornecedores, categorias, dir).importar();
    ResumoImportacao rAlc = new CargaAlcadas(alcadas, dir).importar();

    assertThat(rCat.criados()).isEqualTo(1);
    assertThat(rCat.erros()).hasSize(1);

    assertThat(rForn.criados()).isEqualTo(2);
    assertThat(rForn.erros()).hasSize(2);

    assertThat(rCont.criados()).isEqualTo(1);
    assertThat(rCont.erros()).hasSize(2);

    assertThat(rAlc.criados()).isEqualTo(1);
    assertThat(rAlc.erros()).isEmpty();
  }

  @Test
  void commitForaDeRequisicaoHttpGravaRevisaoEnversSemErro() {
    Long id =
        transacao.execute(status ->
            categorias
                .saveAndFlush(
                    Categoria.nova("Categoria Carga Envers Teste", GrupoCategoria.ORDINARIA, false))
                .getId());

    transacao.executeWithoutResult(status -> {
      var leitor = AuditReaderFactory.get(em);
      List<Number> revisoes = leitor.getRevisions(Categoria.class, id);
      assertThat(revisoes).hasSize(1);
      RevisaoAuditoria revisao = leitor.findRevision(RevisaoAuditoria.class, revisoes.get(0));
      assertThat(revisao.getEmail()).isNull();
    });
  }

  private Map<String, ResumoImportacao> executarTodos() {
    Map<String, ResumoImportacao> resumos = new LinkedHashMap<>();
    for (ImportadorCarga importador : importadores) {
      resumos.put(importador.nome(), importador.importar());
    }
    return resumos;
  }

  private void limparCadastrosNaTransacao() {
    jdbc.execute("DELETE FROM alerta");
    jdbc.execute("DELETE FROM comprovante");
    jdbc.execute("DELETE FROM despesa");
    jdbc.execute("DELETE FROM transferencia_interna");
    jdbc.execute("DELETE FROM contrato");
    jdbc.execute("DELETE FROM orcamento");
    jdbc.execute("DELETE FROM fornecedor");
    jdbc.execute("DELETE FROM categoria");
    jdbc.execute("DELETE FROM alcada");
    jdbc.execute("DELETE FROM conta");
  }
}
