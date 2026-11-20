package br.com.condominio.financeiro.cadastro.alcada;

import br.com.condominio.financeiro.armazenamento.ArmazenamentoArquivos;
import br.com.condominio.financeiro.armazenamento.ArquivoArmazenado;
import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.armazenamento.ArquivoInvalidoException;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Alçadas de aprovação. A vigente é a de vigência mais recente. Mudar cria outra linha; a anterior
 * continua no histórico. Só o FINANCEIRO altera.
 */
@Service
public class AlcadaService {

  private final AlcadaRepository alcadas;
  private final ArmazenamentoArquivos armazenamento;
  private final VerificadorPerfil verificador;

  public AlcadaService(
      AlcadaRepository alcadas,
      ArmazenamentoArquivos armazenamento,
      VerificadorPerfil verificador) {
    this.alcadas = alcadas;
    this.armazenamento = armazenamento;
    this.verificador = verificador;
  }

  @Transactional(readOnly = true)
  public Optional<Alcada> vigente() {
    verificador.exigirAcao(Acao.VISUALIZAR);
    return alcadas.findFirstByOrderByVigenteDesdeDesc();
  }

  @Transactional(readOnly = true)
  public List<Alcada> historico() {
    verificador.exigirAcao(Acao.VISUALIZAR);
    return alcadas.findAllByOrderByVigenteDesdeDesc();
  }

  @Transactional
  public Alcada novaAlcada(
      BigDecimal limiteUmaAprovacao,
      BigDecimal limiteAssembleia,
      LocalDate vigenteDesde,
      ArquivoEnviado ata) {
    verificador.exigirAcao(Acao.EDITAR_CADASTROS);
    if (limiteUmaAprovacao == null || limiteAssembleia == null) {
      throw new CampoInvalidoException("limiteUmaAprovacao", "Informe os dois limites.");
    }
    if (limiteUmaAprovacao.signum() < 0 || limiteAssembleia.compareTo(limiteUmaAprovacao) < 0) {
      throw new CampoInvalidoException(
          "limiteAssembleia",
          "O limite da assembleia deve ser igual ou maior que o de uma aprovação.");
    }
    if (vigenteDesde == null) {
      throw new CampoInvalidoException("vigenteDesde", "Informe a data de vigência.");
    }
    Optional<Alcada> atual = alcadas.findFirstByOrderByVigenteDesdeDesc();
    if (atual.isPresent() && !vigenteDesde.isAfter(atual.get().getVigenteDesde())) {
      throw new CampoInvalidoException(
          "vigenteDesde",
          "A nova alçada precisa começar depois da vigente, em "
              + atual.get().getVigenteDesde()
              + ".");
    }
    String chave = null;
    String nome = null;
    if (ata != null && ata.conteudo() != null && ata.conteudo().length > 0) {
      ArquivoArmazenado guardado;
      try {
        guardado = armazenamento.salvar(ata);
      } catch (ArquivoInvalidoException e) {
        throw new CampoInvalidoException("ata", e.getMessage());
      }
      chave = guardado.chave();
      nome = guardado.nomeOriginal();
    }
    return alcadas.save(
        Alcada.nova(limiteUmaAprovacao, limiteAssembleia, vigenteDesde, chave, nome));
  }
}
