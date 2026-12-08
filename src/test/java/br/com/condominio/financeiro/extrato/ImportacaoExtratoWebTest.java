package br.com.condominio.financeiro.extrato;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaDados;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.cadastro.conta.TipoConta;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes da FIN-050: upload de OFX com associação automática por {@code ACCTID} ou manual, guarda
 * do arquivo original, registro de saldo final e idempotência ("61 lançamentos, 0 novos" na segunda
 * importação).
 */
@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class ImportacaoExtratoWebTest extends IntegracaoTest {

  @Autowired MockMvc mvc;
  @Autowired ImportacaoExtratoService servico;
  @Autowired LancamentoExtratoRepository lancamentos;
  @Autowired ArmazenamentoExtrato armazenamento;
  @Autowired ContaRepository contas;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;

  private Usuario financeiro;
  private Conta contaSicoob;

  @BeforeEach
  void preparar() {
    financeiro =
        usuarios.save(Usuario.novo("fin-050@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    contaSicoob =
        contas.save(
            Conta.nova(
                new ContaDados(
                    "Sicoob FIN050",
                    "Sicoob",
                    "4340",
                    "55443-2",
                    TipoConta.CORRENTE,
                    new BigDecimal("10000.00"),
                    LocalDate.of(2025, 1, 1))));
  }

  @Test
  void importarMesmoArquivo61LancamentosDuasVezesNaoDuplicaEGuardaOriginalESaldoFinal()
      throws Exception {
    // LANCADOR não pode acessar /extrato.
    usuarioAtual.definir(Usuario.novo("lanc-050@condominio.com", "Lançador", Perfil.LANCADOR));
    mvc.perform(get("/extrato")).andExpect(status().isForbidden());

    usuarioAtual.definir(financeiro);
    byte[] ofx61 = gerarOfxComNLancamentos("55443-2", 61, "45320.15");
    MockMultipartFile arquivo =
        new MockMultipartFile("arquivo", "outubro-2026.ofx", "application/x-ofx", ofx61);

    // 1ª importação pela tela (associação automática por ACCTID = 55443-2).
    mvc.perform(multipart("/extrato/importar").file(arquivo))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/extrato"))
        .andExpect(
            flash()
                .attribute(
                    "mensagem", org.hamcrest.Matchers.containsString("61 lançamentos, 61 novos")));

    assertThat(lancamentos.countByContaId(contaSicoob.getId())).isEqualTo(61);

    // 2ª importação do mesmo arquivo -> "61 lançamentos, 0 novos", sem duplicar no banco!
    ResumoImportacaoExtrato segunda = servico.importar("outubro-2026.ofx", ofx61, null);
    assertThat(segunda.mensagemResumo()).isEqualTo("61 lançamentos, 0 novos");
    assertThat(segunda.duplicados()).isEqualTo(61);
    assertThat(lancamentos.countByContaId(contaSicoob.getId())).isEqualTo(61);

    // Saldo final informado pelo banco e arquivo original preservados.
    ImportacaoExtrato imp = segunda.importacao();
    assertThat(imp.getSaldoFinal()).isEqualByComparingTo("45320.15");
    assertThat(imp.getDataSaldoFinal()).isEqualTo(LocalDate.of(2026, 10, 31));
    assertThat(Files.exists(armazenamento.resolver(imp.getArquivoChave()))).isTrue();

    // Tela lista a importação e o saldo final.
    var tela = mvc.perform(get("/extrato")).andExpect(status().isOk()).andReturn();
    assertThat(tela.getResponse().getContentAsString())
        .contains("outubro-2026.ofx")
        .contains("R$ 45.320,15");
  }

  @Test
  void acctIdDesconhecidoExigeEscolhaManualDeConta() {
    usuarioAtual.definir(financeiro);
    byte[] ofxOutro = gerarOfxComNLancamentos("99999-9", 2, "100.00");

    assertThatThrownBy(() -> servico.importar("desconhecido.ofx", ofxOutro, null))
        .isInstanceOf(CampoInvalidoException.class)
        .hasMessageContaining("ACCTID");

    // Informando a conta manualmente, importa normalmente.
    ResumoImportacaoExtrato manual =
        servico.importar("desconhecido.ofx", ofxOutro, contaSicoob.getId());
    assertThat(manual.novosLancamentos()).isEqualTo(2);
  }

  private static byte[] gerarOfxComNLancamentos(String acctId, int quantidade, String saldoFinal) {
    StringBuilder sb = new StringBuilder();
    sb.append("OFXHEADER:100\nDATA:OFXSGML\nCHARSET:1252\n<OFX>\n");
    sb.append("<BANKMSGSRSV1><STMTTRNRS><STMTRS>\n");
    sb.append("<BANKACCTFROM><ACCTID>").append(acctId).append("</BANKACCTFROM>\n");
    sb.append("<BANKTRANLIST><DTSTART>20261001<DTEND>20261031\n");
    for (int i = 1; i <= quantidade; i++) {
      sb.append("<STMTTRN>\n");
      sb.append("<DTPOSTED>202610")
          .append(String.format("%02d", Math.min(28, (i % 28) + 1)))
          .append("120000[-3:BRT]\n");
      sb.append("<TRNAMT>").append(i % 5 == 0 ? "100.00" : "-50.00").append("\n");
      sb.append("<FITID>FIT-").append(acctId).append("-").append(i).append("\n");
      sb.append("<MEMO>Lancamento ").append(i).append("\n");
      sb.append("</STMTTRN>\n");
    }
    sb.append("</BANKTRANLIST>\n");
    sb.append("<LEDGERBAL><BALAMT>").append(saldoFinal).append("<DTASOF>20261031</LEDGERBAL>\n");
    sb.append("</STMTRS></STMTTRNRS></BANKMSGSRSV1></OFX>\n");
    return sb.toString().getBytes(StandardCharsets.ISO_8859_1);
  }
}
