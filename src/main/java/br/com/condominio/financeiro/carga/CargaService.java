package br.com.condominio.financeiro.carga;

import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Execução da carga inicial pela tela de administração (FIN-022). Restrita ao FINANCEIRO. Cada
 * importador roda em sua própria transação e falhas de leitura entram no resumo daquela etapa.
 */
@Service
public class CargaService {

  private final List<ImportadorCarga> importadores;
  private final VerificadorPerfil verificador;

  public CargaService(List<ImportadorCarga> importadores, VerificadorPerfil verificador) {
    this.importadores = importadores;
    this.verificador = verificador;
  }

  public List<String> importadoresDisponiveis() {
    verificador.exigirAcao(Acao.EDITAR_CADASTROS);
    return importadores.stream().map(ImportadorCarga::nome).toList();
  }

  public ResultadoCarga executar() {
    verificador.exigirAcao(Acao.EDITAR_CADASTROS);
    List<ResultadoCarga.Item> itens = new ArrayList<>();
    for (ImportadorCarga importador : importadores) {
      try {
        ResumoImportacao resumo = importador.importar();
        itens.add(
            new ResultadoCarga.Item(
                importador.nome(), resumo.criados(), resumo.ignorados(), resumo.erros()));
      } catch (CsvInvalidoException | UncheckedIOException e) {
        itens.add(new ResultadoCarga.Item(importador.nome(), 0, 0, List.of(e.getMessage())));
      }
    }
    return new ResultadoCarga(itens);
  }
}
