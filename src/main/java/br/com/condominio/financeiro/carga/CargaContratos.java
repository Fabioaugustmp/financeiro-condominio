package br.com.condominio.financeiro.carga;

import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.contrato.Contrato;
import br.com.condominio.financeiro.cadastro.contrato.ContratoDados;
import br.com.condominio.financeiro.cadastro.contrato.ContratoRepository;
import br.com.condominio.financeiro.cadastro.contrato.SituacaoContrato;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorRepository;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Importa {@code dados/contratos.csv}. Chave natural: fornecedor + objeto do contrato (sem
 * diferenciar maiúsculas).
 */
@Component
@Order(3)
class CargaContratos implements ImportadorCarga {

  private static final DateTimeFormatter DATA_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

  private final ContratoRepository contratos;
  private final FornecedorRepository fornecedores;
  private final CategoriaRepository categorias;
  private final Path arquivo;

  CargaContratos(
      ContratoRepository contratos,
      FornecedorRepository fornecedores,
      CategoriaRepository categorias,
      @Value("${carga.pasta:dados}") String pasta) {
    this.contratos = contratos;
    this.fornecedores = fornecedores;
    this.categorias = categorias;
    this.arquivo = Path.of(pasta, "contratos.csv");
  }

  @Override
  public String nome() {
    return "contratos";
  }

  @Override
  @Transactional
  public ResumoImportacao importar() {
    int criados = 0;
    int ignorados = 0;
    List<String> erros = new ArrayList<>();
    for (LeitorCsv.Linha linha : LeitorCsv.ler(arquivo)) {
      String nomeFornecedor = linha.get("Fornecedor");
      String objeto = linha.get("Objeto");
      if (objeto.isBlank()) {
        erros.add("Linha " + linha.numero() + ": objeto do contrato está vazio.");
        continue;
      }
      Optional<Fornecedor> fornecedor = fornecedores.findByNomeIgnoreCase(nomeFornecedor);
      if (fornecedor.isEmpty()) {
        erros.add(
            "Linha "
                + linha.numero()
                + " ("
                + objeto
                + "): fornecedor \""
                + nomeFornecedor
                + "\" não encontrado.");
        continue;
      }
      if (contratos.existsByFornecedorIdAndObjetoIgnoreCase(fornecedor.get().getId(), objeto)) {
        ignorados++;
        continue;
      }
      String nomeCategoria = linha.get("Categoria");
      Optional<Categoria> categoria = categorias.findByNomeIgnoreCase(nomeCategoria);
      if (categoria.isEmpty()) {
        erros.add(
            "Linha "
                + linha.numero()
                + " ("
                + objeto
                + "): categoria \""
                + nomeCategoria
                + "\" não encontrada.");
        continue;
      }
      BigDecimal valorMensal;
      try {
        valorMensal = lerValorOpcional(linha.get("Valor mensal de referência (R$)"));
      } catch (NumberFormatException e) {
        erros.add(
            "Linha "
                + linha.numero()
                + " ("
                + objeto
                + "): valor mensal inválido \""
                + linha.get("Valor mensal de referência (R$)")
                + "\".");
        continue;
      }
      Integer parcelasTotais;
      try {
        parcelasTotais = lerInteiroOpcional(linha.get("Parcelas totais"));
      } catch (NumberFormatException e) {
        erros.add(
            "Linha "
                + linha.numero()
                + " ("
                + objeto
                + "): parcelas totais inválidas \""
                + linha.get("Parcelas totais")
                + "\".");
        continue;
      }
      if (parcelasTotais != null && parcelasTotais < 1) {
        erros.add(
            "Linha "
                + linha.numero()
                + " ("
                + objeto
                + "): total de parcelas deve ser pelo menos 1.");
        continue;
      }
      LocalDate inicio;
      try {
        inicio = lerDataOpcional(linha.get("Início"));
      } catch (DateTimeParseException e) {
        erros.add(
            "Linha "
                + linha.numero()
                + " ("
                + objeto
                + "): data de início inválida \""
                + linha.get("Início")
                + "\".");
        continue;
      }
      SituacaoContrato situacao = lerSituacao(linha.get("Situação"));
      if (situacao == null) {
        erros.add(
            "Linha "
                + linha.numero()
                + " ("
                + objeto
                + "): situação desconhecida \""
                + linha.get("Situação")
                + "\".");
        continue;
      }
      boolean pagamentoEmPartes = objeto.toLowerCase(Locale.ROOT).contains("partes");
      ContratoDados dados =
          new ContratoDados(
              fornecedor.get().getId(),
              categoria.get().getId(),
              objeto,
              valorMensal,
              parcelasTotais,
              inicio,
              null,
              null,
              null,
              pagamentoEmPartes,
              situacao,
              null);
      contratos.save(Contrato.novo(dados, fornecedor.get(), categoria.get()));
      criados++;
    }
    return new ResumoImportacao(criados, ignorados, erros);
  }

  private static BigDecimal lerValorOpcional(String texto) {
    if (texto.isBlank()) {
      return null;
    }
    BigDecimal valor = new BigDecimal(texto.replace(",", "."));
    if (valor.signum() < 0) {
      throw new NumberFormatException("Valor negativo: " + texto);
    }
    return valor;
  }

  private static Integer lerInteiroOpcional(String texto) {
    return texto.isBlank() ? null : Integer.valueOf(texto);
  }

  private static LocalDate lerDataOpcional(String texto) {
    if (texto.isBlank()) {
      return null;
    }
    if (texto.contains("/")) {
      return LocalDate.parse(texto, DATA_BR);
    }
    return LocalDate.parse(texto);
  }

  private static SituacaoContrato lerSituacao(String texto) {
    return switch (texto.toLowerCase(Locale.ROOT)) {
      case "vigente" -> SituacaoContrato.VIGENTE;
      case "encerrado" -> SituacaoContrato.ENCERRADO;
      default -> null;
    };
  }
}
