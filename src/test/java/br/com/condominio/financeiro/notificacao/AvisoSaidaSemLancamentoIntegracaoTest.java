package br.com.condominio.financeiro.notificacao;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaDados;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.cadastro.conta.TipoConta;
import br.com.condominio.financeiro.extrato.ConciliacaoService;
import br.com.condominio.financeiro.extrato.ImportacaoExtratoService;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;

/**
 * Teste da FIN-053: envia e-mail ao FINANCEIRO e ao SINDICO ativos para cada saída do extrato
 * marcada como {@code SEM_CORRESPONDENTE} (e nunca para LANCADOR, REVISOR ou usuários inativos).
 */
@Import(UsuarioAtualFixoConfig.class)
class AvisoSaidaSemLancamentoIntegracaoTest extends IntegracaoTest {

  @Autowired ImportacaoExtratoService importacaoService;
  @Autowired ConciliacaoService conciliacaoService;
  @Autowired JavaMailSenderFalso mailSender;
  @Autowired ContaRepository contas;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired JdbcTemplate jdbc;

  private final List<Long> contasCriadas = new ArrayList<>();
  private final List<Long> usuariosCriados = new ArrayList<>();

  @AfterEach
  void limpar() {
    for (Long contaId : contasCriadas) {
      jdbc.update("DELETE FROM lancamento_extrato WHERE conta_id = ?", contaId);
      jdbc.update("DELETE FROM importacao_extrato WHERE conta_id = ?", contaId);
      jdbc.update("DELETE FROM conta WHERE id = ?", contaId);
    }
    for (Long usuarioId : usuariosCriados) {
      jdbc.update("DELETE FROM usuario WHERE id = ?", usuarioId);
    }
    contasCriadas.clear();
    usuariosCriados.clear();
    mailSender.limpar();
  }

  @Test
  void enviaEmailParaFinanceiroESindicoEmCadaSaidaSemCorrespondente() {
    Usuario financeiro =
        criarUsuario("fin-053@condominio.com", "Financeiro 053", Perfil.FINANCEIRO);
    Usuario sindico = criarUsuario("sind-053@condominio.com", "Síndico 053", Perfil.SINDICO);
    Usuario lancador = criarUsuario("lanc-053@condominio.com", "Lançador 053", Perfil.LANCADOR);
    Usuario revisor = criarUsuario("rev-053@condominio.com", "Revisor 053", Perfil.REVISOR);
    Usuario sindicoInativo =
        criarUsuario("sind-inativo-053@condominio.com", "Ex-Síndico", Perfil.SINDICO);
    sindicoInativo.desativar();
    usuarios.save(sindicoInativo);

    Conta conta =
        contas.save(
            Conta.nova(
                new ContaDados(
                    "Sicoob FIN053",
                    "Sicoob",
                    "4340",
                    "53001-1",
                    TipoConta.CORRENTE,
                    new BigDecimal("10000.00"),
                    LocalDate.of(2025, 1, 1))));
    contasCriadas.add(conta.getId());

    usuarioAtual.definir(financeiro);
    String ofx =
        """
        OFXHEADER:100
        DATA:OFXSGML
        CHARSET:1252
        <OFX>
        <BANKMSGSRSV1><STMTTRNRS><STMTRS>
        <BANKACCTFROM><ACCTID>53001-1</ACCTID></BANKACCTFROM>
        <BANKTRANLIST>
        <STMTTRN><DTPOSTED>20261021100000[-3:BRT]<TRNAMT>-350.00<FITID>FIT-53-1<MEMO>PIX ENVIADO DESCONHECIDO</STMTTRN>
        <STMTTRN><DTPOSTED>20261022100000[-3:BRT]<TRNAMT>-89.50<FITID>FIT-53-2<MEMO>DEBITO AVULSO</STMTTRN>
        <STMTTRN><DTPOSTED>20261023100000[-3:BRT]<TRNAMT>120.00<FITID>FIT-53-IN<MEMO>CREDITO SEM ENTRADA</STMTTRN>
        </BANKTRANLIST>
        <LEDGERBAL><BALAMT>9680.50<DTASOF>20261031</LEDGERBAL>
        </STMTRS></STMTTRNRS></BANKMSGSRSV1>
        </OFX>
        """;
    importacaoService.importar("out-53.ofx", ofx.getBytes(StandardCharsets.ISO_8859_1), null);

    mailSender.limpar();
    conciliacaoService.conciliarAutomaticamente(conta.getId());

    // 2 saídas sem correspondente => 2 e-mails (crédito não dispara aviso de saída).
    List<SimpleMailMessage> enviados = mailSender.enviados();
    assertThat(enviados).hasSize(2);
    assertThat(enviados)
        .allSatisfy(msg -> {
          assertThat(msg.getTo())
              .contains(financeiro.getEmail(), sindico.getEmail())
              .doesNotContain(lancador.getEmail(), revisor.getEmail(), sindicoInativo.getEmail());
          assertThat(msg.getSubject()).contains("Saída no extrato sem lançamento");
        });
    assertThat(enviados)
        .anySatisfy(
            m -> assertThat(m.getText()).contains("PIX ENVIADO DESCONHECIDO").contains("FIT-53-1"))
        .anySatisfy(m -> assertThat(m.getText()).contains("DEBITO AVULSO").contains("FIT-53-2"));

    // Rodar novamente não reenvia duplicado para itens já avisados.
    mailSender.limpar();
    conciliacaoService.conciliarAutomaticamente(conta.getId());
    assertThat(mailSender.enviados()).isEmpty();
  }

  private Usuario criarUsuario(String email, String nome, Perfil perfil) {
    Usuario u = usuarios.save(Usuario.novo(email, nome, perfil));
    usuariosCriados.add(u.getId());
    return u;
  }
}
