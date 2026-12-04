package br.com.condominio.financeiro.carga;

import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Importa dados/categorias.csv. Chave natural: nome da categoria (sem diferenciar maiúsculas). */
@Component
@Order(1)
class CargaCategorias implements ImportadorCarga {

  private static final Map<String, GrupoCategoria> GRUPOS =
      Map.of(
          "Ordinária", GrupoCategoria.ORDINARIA,
          "Manutenção", GrupoCategoria.MANUTENCAO,
          "Obra", GrupoCategoria.OBRA,
          "Transferência", GrupoCategoria.TRANSFERENCIA);

  private final CategoriaRepository categorias;
  private final Path arquivo;

  CargaCategorias(CategoriaRepository categorias, @Value("${carga.pasta:dados}") String pasta) {
    this.categorias = categorias;
    this.arquivo = Path.of(pasta, "categorias.csv");
  }

  @Override
  public String nome() {
    return "categorias";
  }

  @Override
  @Transactional
  public ResumoImportacao importar() {
    int criados = 0;
    int ignorados = 0;
    List<String> erros = new ArrayList<>();
    for (LeitorCsv.Linha linha : LeitorCsv.ler(arquivo)) {
      String nome = linha.get("Categoria");
      GrupoCategoria grupo = GRUPOS.get(linha.get("Grupo"));
      if (grupo == null) {
        erros.add(
            "Linha " + linha.numero() + ": grupo desconhecido \"" + linha.get("Grupo") + "\".");
        continue;
      }
      if (categorias.existsByNomeIgnoreCase(nome)) {
        ignorados++;
        continue;
      }
      boolean fundo = "Sim".equalsIgnoreCase(linha.get("Pode usar fundo de reserva"));
      categorias.save(Categoria.nova(nome, grupo, fundo));
      criados++;
    }
    return new ResumoImportacao(criados, ignorados, erros);
  }
}
