package br.com.condominio.financeiro.extrato;

import static br.com.condominio.financeiro.config.RelogioConfig.FUSO;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Leitor de arquivos OFX 1.x (SGML) e OFX 2.x (XML), em ISO-8859-1 e UTF-8 (FIN-049). Extrai {@code
 * ACCTID}, {@code DTSTART}/{@code DTEND}, blocos {@code STMTTRN} ({@code FITID}, {@code DTPOSTED},
 * {@code TRNAMT}, {@code NAME}, {@code MEMO}) e {@code LEDGERBAL} ({@code BALAMT}, {@code DTASOF}).
 */
@Component
public class OfxParser {

  private static final Pattern ENCODING_XML =
      Pattern.compile("encoding\\s*=\\s*[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
  private static final Pattern HEADER_CHARSET =
      Pattern.compile("(?m)^CHARSET\\s*:\\s*([^\\r\\n]+)", Pattern.CASE_INSENSITIVE);
  private static final Pattern HEADER_ENCODING =
      Pattern.compile("(?m)^ENCODING\\s*:\\s*([^\\r\\n]+)", Pattern.CASE_INSENSITIVE);
  private static final Pattern BLOCO_STMTTRN = Pattern.compile("(?is)<STMTTRN>(.*?)</STMTTRN>");
  private static final Pattern SPLIT_STMTTRN = Pattern.compile("(?i)<STMTTRN>");
  private static final Pattern BLOCO_LEDGERBAL =
      Pattern.compile(
          "(?is)<LEDGERBAL>(.*?)(?:</LEDGERBAL>|<(?:AVAILBAL|BALLIST|/STMTRS|/CCSTMTRS))");
  private static final Pattern DATA_OFX =
      Pattern.compile(
          "^(\\d{4})(\\d{2})(\\d{2})(?:(\\d{2})(\\d{2})(\\d{2}))?(?:\\.\\d+)?(?:\\[([+-]?\\d+(?:\\.\\d+)?)(?::[^\\]]*)?\\])?");
  private static final Pattern ENTIDADE_NUMERICA = Pattern.compile("&#(\\d+);");

  public OfxExtrato parse(byte[] bytes) {
    if (bytes == null || bytes.length == 0) {
      throw new OfxInvalidoException("O arquivo OFX está vazio.");
    }
    String texto = decodificar(bytes);
    return parse(texto);
  }

  public OfxExtrato parse(String conteudo) {
    if (conteudo == null || conteudo.isBlank()) {
      throw new OfxInvalidoException("O arquivo OFX está vazio.");
    }
    if (!conteudo.toUpperCase(Locale.ROOT).contains("<OFX")) {
      throw new OfxInvalidoException("O arquivo enviado não é um extrato OFX válido.");
    }

    String acctId = extrairTag(conteudo, "ACCTID");
    LocalDate dataInicio = interpretarDataOpcional(extrairTag(conteudo, "DTSTART"));
    LocalDate dataFim = interpretarDataOpcional(extrairTag(conteudo, "DTEND"));

    BigDecimal saldoFinal = null;
    LocalDate dataSaldoFinal = null;
    Matcher ledger = BLOCO_LEDGERBAL.matcher(conteudo);
    if (ledger.find()) {
      String blocoSaldo = ledger.group(1);
      String balamt = extrairTag(blocoSaldo, "BALAMT");
      if (!balamt.isEmpty()) {
        saldoFinal = interpretarValor(balamt);
      }
      dataSaldoFinal = interpretarDataOpcional(extrairTag(blocoSaldo, "DTASOF"));
    }

    List<OfxTransacao> transacoes = extrairTransacoes(conteudo);
    return new OfxExtrato(
        acctId, dataInicio, dataFim, saldoFinal, dataSaldoFinal, List.copyOf(transacoes));
  }

  private static List<OfxTransacao> extrairTransacoes(String conteudo) {
    List<String> blocos = new ArrayList<>();
    Matcher fechado = BLOCO_STMTTRN.matcher(conteudo);
    while (fechado.find()) {
      blocos.add(fechado.group(1));
    }
    // Fallback para SGML sem tag de fechamento </STMTTRN>.
    if (blocos.isEmpty()) {
      String[] partes = SPLIT_STMTTRN.split(conteudo);
      for (int i = 1; i < partes.length; i++) {
        String parte = partes[i];
        int fimLista = parte.toUpperCase(Locale.ROOT).indexOf("</BANKTRANLIST>");
        if (fimLista >= 0) {
          parte = parte.substring(0, fimLista);
        }
        blocos.add(parte);
      }
    }

    List<OfxTransacao> transacoes = new ArrayList<>(blocos.size());
    for (String bloco : blocos) {
      String fitid = extrairTag(bloco, "FITID");
      String dtPosted = extrairTag(bloco, "DTPOSTED");
      String trnAmt = extrairTag(bloco, "TRNAMT");
      if (fitid.isEmpty() || dtPosted.isEmpty() || trnAmt.isEmpty()) {
        throw new OfxInvalidoException(
            "Lançamento OFX incompleto (FITID, DTPOSTED e TRNAMT são obrigatórios).");
      }
      LocalDate data = interpretarData(dtPosted);
      BigDecimal valor = interpretarValor(trnAmt);
      String nome = extrairTag(bloco, "NAME");
      String memo = extrairTag(bloco, "MEMO");
      transacoes.add(new OfxTransacao(fitid, data, valor, nome, memo));
    }
    return transacoes;
  }

  private static String decodificar(byte[] bytes) {
    int limiteCabecalho = Math.min(bytes.length, 512);
    String cabecalho = new String(bytes, 0, limiteCabecalho, StandardCharsets.ISO_8859_1);
    Charset declarado = detectarCharset(cabecalho);
    if (declarado != null) {
      if (StandardCharsets.UTF_8.equals(declarado) && !ehUtf8Valido(bytes)) {
        return new String(bytes, StandardCharsets.ISO_8859_1);
      }
      return removerBom(new String(bytes, declarado));
    }
    if (ehUtf8Valido(bytes)) {
      return removerBom(new String(bytes, StandardCharsets.UTF_8));
    }
    return new String(bytes, StandardCharsets.ISO_8859_1);
  }

  private static Charset detectarCharset(String cabecalho) {
    Matcher xml = ENCODING_XML.matcher(cabecalho);
    if (xml.find()) {
      return resolverCharset(xml.group(1));
    }
    Matcher encoding = HEADER_ENCODING.matcher(cabecalho);
    if (encoding.find()) {
      String enc = encoding.group(1).trim().toUpperCase(Locale.ROOT);
      if (enc.contains("UTF-8") || enc.contains("UTF8")) {
        return StandardCharsets.UTF_8;
      }
    }
    Matcher charset = HEADER_CHARSET.matcher(cabecalho);
    if (charset.find()) {
      String cs = charset.group(1).trim().toUpperCase(Locale.ROOT);
      if (cs.contains("1252") || cs.contains("8859")) {
        return StandardCharsets.ISO_8859_1;
      }
      if (cs.contains("UTF")) {
        return StandardCharsets.UTF_8;
      }
    }
    return null;
  }

  private static Charset resolverCharset(String nome) {
    String limpo = nome.trim().toUpperCase(Locale.ROOT);
    if (limpo.contains("UTF-8") || limpo.contains("UTF8")) {
      return StandardCharsets.UTF_8;
    }
    if (limpo.contains("8859") || limpo.contains("1252") || limpo.contains("LATIN")) {
      return StandardCharsets.ISO_8859_1;
    }
    return Charset.isSupported(limpo) ? Charset.forName(limpo) : StandardCharsets.ISO_8859_1;
  }

  private static boolean ehUtf8Valido(byte[] bytes) {
    CharsetDecoder decoder =
        StandardCharsets.UTF_8
            .newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT);
    try {
      decoder.decode(ByteBuffer.wrap(bytes));
      return true;
    } catch (CharacterCodingException e) {
      return false;
    }
  }

  private static String removerBom(String texto) {
    return !texto.isEmpty() && texto.charAt(0) == '\uFEFF' ? texto.substring(1) : texto;
  }

  private static String extrairTag(String bloco, String tag) {
    Pattern p = Pattern.compile("(?i)<" + tag + ">([^<\\r\\n]*)");
    Matcher m = p.matcher(bloco);
    if (!m.find()) {
      return "";
    }
    return desescaparXml(m.group(1).trim());
  }

  private static String desescaparXml(String texto) {
    if (!texto.contains("&")) {
      return texto;
    }
    String s =
        texto
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'");
    Matcher m = ENTIDADE_NUMERICA.matcher(s);
    StringBuilder sb = new StringBuilder();
    while (m.find()) {
      int codigo = Integer.parseInt(m.group(1));
      m.appendReplacement(sb, Matcher.quoteReplacement(String.valueOf((char) codigo)));
    }
    m.appendTail(sb);
    return sb.toString();
  }

  private static LocalDate interpretarDataOpcional(String texto) {
    return texto == null || texto.isBlank() ? null : interpretarData(texto);
  }

  static LocalDate interpretarData(String texto) {
    Matcher m = DATA_OFX.matcher(texto.trim());
    if (!m.find()) {
      throw new OfxInvalidoException("Data OFX inválida: '" + texto + "'.");
    }
    int ano = Integer.parseInt(m.group(1));
    int mes = Integer.parseInt(m.group(2));
    int dia = Integer.parseInt(m.group(3));
    LocalDate dataBase = LocalDate.of(ano, mes, dia);
    String horaStr = m.group(4);
    String offsetStr = m.group(7);
    if (horaStr != null && offsetStr != null) {
      int hora = Integer.parseInt(horaStr);
      int minuto = Integer.parseInt(m.group(5));
      int segundo = Integer.parseInt(m.group(6));
      int segundosOffset = (int) Math.round(Double.parseDouble(offsetStr) * 3600.0);
      OffsetDateTime odt =
          OffsetDateTime.of(
              LocalDateTime.of(
                  dataBase.getYear(),
                  dataBase.getMonthValue(),
                  dataBase.getDayOfMonth(),
                  hora,
                  minuto,
                  segundo),
              ZoneOffset.ofTotalSeconds(segundosOffset));
      return odt.atZoneSameInstant(FUSO).toLocalDate();
    }
    return dataBase;
  }

  static BigDecimal interpretarValor(String texto) {
    String limpo = texto.trim().replace(" ", "");
    int ultimaVirgula = limpo.lastIndexOf(',');
    int ultimoPonto = limpo.lastIndexOf('.');
    String normalizado;
    if (ultimaVirgula > ultimoPonto) {
      normalizado = limpo.replace(".", "").replace(",", ".");
    } else if (ultimoPonto > ultimaVirgula && ultimaVirgula >= 0) {
      normalizado = limpo.replace(",", "");
    } else {
      normalizado = limpo.replace(",", ".");
    }
    try {
      return new BigDecimal(normalizado).setScale(2, RoundingMode.HALF_EVEN);
    } catch (NumberFormatException e) {
      throw new OfxInvalidoException("Valor OFX inválido: '" + texto + "'.", e);
    }
  }
}
