package br.com.condominio.financeiro.carga;

import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorDados;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.SituacaoFornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.TipoFornecedor;
import br.com.condominio.financeiro.comum.Documentos;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Importa dados/fornecedores.csv. Chave natural: nome padronizado. CPF/CNPJ inválido não bloqueia a
 * linha: o fornecedor entra sem documento (pendência) e o erro vai para o resumo.
 */
@Component
@Order(2)
class CargaFornecedores implements ImportadorCarga {

  private final FornecedorRepository fornecedores;
  private final CategoriaRepository categorias;
  private final Path arquivo;

  CargaFornecedores(
      FornecedorRepository fornecedores,
      CategoriaRepository categorias,
      @Value("${carga.pasta:dados}") String pasta) {
    this.fornecedores = fornecedores;
    this.categorias = categorias;
    this.arquivo = Path.of(pasta, "fornecedores.csv");
  }

  @Override
  public String nome() {
    return "fornecedores";
  }

  @Override
  @Transactional
  public ResumoImportacao importar() {
    int criados = 0;
    int ignorados = 0;
    List<String> erros = new ArrayList<>();
    for (LeitorCsv.Linha linha : LeitorCsv.ler(arquivo)) {
      String nome = linha.get("Nome padronizado");
      if (fornecedores.existsByNomeIgnoreCase(nome)) {
        ignorados++;
        continue;
      }
      String documentoOriginal = linha.get("CNPJ/CPF");
      String documento = documentoOriginal;
      if (!documento.isBlank() && !Documentos.valido(documento)) {
        erros.add(
            "Linha "
                + linha.numero()
                + " ("
                + nome
                + "): CPF/CNPJ inválido \""
                + documentoOriginal
                + "\"; cadastrado sem documento.");
        documento = "";
      }
      TipoFornecedor tipo;
      try {
        tipo = TipoFornecedor.valueOf(linha.get("Tipo").toUpperCase(Locale.ROOT));
      } catch (IllegalArgumentException e) {
        erros.add(
            "Linha "
                + linha.numero()
                + " ("
                + nome
                + "): tipo desconhecido \""
                + linha.get("Tipo")
                + "\".");
        continue;
      }
      Categoria categoria = null;
      String nomeCategoria = linha.get("Categoria padrão");
      if (!nomeCategoria.isBlank()) {
        categoria = categorias.findByNomeIgnoreCase(nomeCategoria).orElse(null);
        if (categoria == null) {
          erros.add(
              "Linha "
                  + linha.numero()
                  + " ("
                  + nome
                  + "): categoria \""
                  + nomeCategoria
                  + "\" não existe; cadastrado sem categoria.");
        }
      }
      SituacaoFornecedor situacao =
          "Sim".equalsIgnoreCase(linha.get("Ativo"))
              ? SituacaoFornecedor.ATIVO
              : SituacaoFornecedor.INATIVO;
      FornecedorDados dados = new FornecedorDados(nome, documento, tipo, null, null, situacao);
      Fornecedor fornecedor = Fornecedor.novo(dados, categoria, situacao);
      fornecedor.registrarGrafiasAntigas(linha.get("Grafias encontradas na planilha anterior"));
      fornecedores.save(fornecedor);
      criados++;
    }
    return new ResumoImportacao(criados, ignorados, erros);
  }
}
