package br.com.condominio.financeiro.espelho;

import org.springframework.web.client.RestClient;

/**
 * Utilitário de linha de comando para autorização OAuth única ({@code auth}) e diagnóstico de
 * leitura da planilha ({@code diagnostico}), executado no contêiner {@code ferramentas} (FIN-081).
 */
public final class EspelhoCli {

  private EspelhoCli() {}

  public static void main(String[] args) {
    String comando = args.length == 0 ? "" : args[0].trim().toLowerCase();
    EspelhoProperties props = EspelhoProperties.doAmbiente();
    ArmazenamentoTokenGoogle armazenamento = new ArmazenamentoTokenGoogle(props.tokenFile());
    switch (comando) {
      case "auth" -> {
        AutorizadorOAuthGoogle autorizador =
            new AutorizadorOAuthGoogle(props, armazenamento, RestClient.builder());
        autorizador.executarFluxoInterativo();
      }
      case "diagnostico" -> {
        CredencialGoogle credencial = new CredencialGoogle(props, armazenamento);
        ClienteSheets sheets = new ClienteSheets(RestClient.builder(), props, credencial);
        DiagnosticoEspelho diagnostico = new DiagnosticoEspelho(sheets, props);
        DiagnosticoEspelho.ResultadoDiagnostico res = diagnostico.executar();
        System.out.println("Planilha: " + res.titulo());
        System.out.println("Localidade: " + res.locale());
        for (DiagnosticoEspelho.AbaDiagnostico aba : res.abas()) {
          System.out.println(
              "Aba "
                  + aba.nome()
                  + " (A1:"
                  + aba.colunaFinal()
                  + "1): "
                  + String.join(" | ", aba.cabecalhos()));
        }
      }
      default -> {
        System.err.println("Uso: EspelhoCli <auth|diagnostico>");
        System.exit(2);
      }
    }
  }
}
