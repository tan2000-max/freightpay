package com.freightpay.common.text;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

public final class TextNormalizer {

  private static final Pattern WHITESPACE = Pattern.compile("(?U)\\s+");

  private TextNormalizer() {}

  public static String display(String value) {
    if (value == null) {
      return null;
    }
    String normalized =
        WHITESPACE
            .matcher(Normalizer.normalize(value, Normalizer.Form.NFKC).trim())
            .replaceAll(" ");
    return normalized.isEmpty() ? null : normalized;
  }

  public static String key(String value) {
    String display = display(value);
    return display == null ? null : display.toUpperCase(Locale.ROOT);
  }
}
