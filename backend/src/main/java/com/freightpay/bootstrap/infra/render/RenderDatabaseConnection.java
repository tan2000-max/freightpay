package com.freightpay.bootstrap.infra.render;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import lombok.Builder;
import lombok.Data;
import org.springframework.web.util.UriUtils;

@Data
@Builder
public class RenderDatabaseConnection {

  private String jdbcUrl;
  private String username;
  private String password;

  public static RenderDatabaseConnection parse(String value) {
    if (value == null || value.isBlank()) {
      throw new IllegalStateException("DATABASE_URL is required");
    }

    URI uri;
    try {
      uri = URI.create(value);
    } catch (IllegalArgumentException exception) {
      throw new IllegalStateException("DATABASE_URL is invalid", exception);
    }
    if (!("postgresql".equals(uri.getScheme()) || "postgres".equals(uri.getScheme()))) {
      throw new IllegalStateException("DATABASE_URL must use the postgresql scheme");
    }
    if (uri.getHost() == null || uri.getRawPath() == null || uri.getRawPath().length() < 2) {
      throw new IllegalStateException("DATABASE_URL must include a host and database");
    }

    String userInfo = uri.getRawUserInfo();
    int separator = userInfo == null ? -1 : userInfo.indexOf(':');
    if (separator < 1 || separator == userInfo.length() - 1) {
      throw new IllegalStateException("DATABASE_URL must include a username and password");
    }

    String host = uri.getHost().contains(":") ? "[" + uri.getHost() + "]" : uri.getHost();
    String query = uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery();
    return RenderDatabaseConnection.builder()
        .jdbcUrl(
            "jdbc:postgresql://"
                + host
                + ":"
                + (uri.getPort() < 0 ? 5432 : uri.getPort())
                + uri.getRawPath()
                + query)
        .username(UriUtils.decode(userInfo.substring(0, separator), StandardCharsets.UTF_8))
        .password(UriUtils.decode(userInfo.substring(separator + 1), StandardCharsets.UTF_8))
        .build();
  }
}
