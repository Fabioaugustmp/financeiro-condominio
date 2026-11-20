package br.com.condominio.financeiro.comum;

/**
 * CPF e CNPJ: normalização (só dígitos), verificação dos dígitos verificadores e formatação. Vazio
 * é permitido: CNPJ ausente fica como pendência no cadastro, não como erro.
 */
public final class Documentos {

  private static final int[] PESOS_CNPJ_1 = {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
  private static final int[] PESOS_CNPJ_2 = {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};

  private Documentos() {}

  /** Mantém só os dígitos. {@code null} vira vazio. */
  public static String normalizar(String documento) {
    return documento == null ? "" : documento.replaceAll("\\D", "");
  }

  /** Verdadeiro para vazio, ou para um CPF/CNPJ com dígitos verificadores corretos. */
  public static boolean valido(String documento) {
    String digitos = normalizar(documento);
    if (digitos.isEmpty()) {
      return true;
    }
    return switch (digitos.length()) {
      case 11 -> cpfValido(digitos);
      case 14 -> cnpjValido(digitos);
      default -> false;
    };
  }

  /** {@code 97458533000153} vira {@code 97.458.533/0001-53}; CPF vira {@code 123.456.789-09}. */
  public static String formatar(String documento) {
    String d = normalizar(documento);
    if (d.length() == 11) {
      return d.replaceFirst("(\\d{3})(\\d{3})(\\d{3})(\\d{2})", "$1.$2.$3-$4");
    }
    if (d.length() == 14) {
      return d.replaceFirst("(\\d{2})(\\d{3})(\\d{3})(\\d{4})(\\d{2})", "$1.$2.$3/$4-$5");
    }
    return d;
  }

  /** Para listas: {@code ***.456.789-**}. Mostra o meio do CPF e esconde o resto. */
  public static String mascararCpf(String documento) {
    String d = normalizar(documento);
    if (d.length() != 11) {
      return formatar(d);
    }
    return "***." + d.substring(3, 6) + "." + d.substring(6, 9) + "-**";
  }

  static boolean cpfValido(String d) {
    if (todosIguais(d)) {
      return false;
    }
    int primeiro = digitoCpf(d, 9);
    int segundo = digitoCpf(d, 10);
    return primeiro == d.charAt(9) - '0' && segundo == d.charAt(10) - '0';
  }

  private static int digitoCpf(String d, int tamanho) {
    int soma = 0;
    for (int i = 0; i < tamanho; i++) {
      soma += (d.charAt(i) - '0') * (tamanho + 1 - i);
    }
    int resto = (soma * 10) % 11;
    return resto == 10 ? 0 : resto;
  }

  static boolean cnpjValido(String d) {
    if (todosIguais(d)) {
      return false;
    }
    int primeiro = digitoCnpj(d, 12, PESOS_CNPJ_1);
    int segundo = digitoCnpj(d, 13, PESOS_CNPJ_2);
    return primeiro == d.charAt(12) - '0' && segundo == d.charAt(13) - '0';
  }

  private static int digitoCnpj(String d, int tamanho, int[] pesos) {
    int soma = 0;
    for (int i = 0; i < tamanho; i++) {
      soma += (d.charAt(i) - '0') * pesos[i];
    }
    int resto = soma % 11;
    return resto < 2 ? 0 : 11 - resto;
  }

  private static boolean todosIguais(String d) {
    return d.chars().distinct().count() == 1;
  }
}
