package com.freightpay.bootstrap.infra.render;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class RenderDatabaseConnectionTest {

  @Test
  void parsesRenderConnectionUriAndPercentEncodedCredentials() {
    RenderDatabaseConnection connection =
        RenderDatabaseConnection.parse(
            "postgresql://freight%2Bpay:p%40ss%3Aword@dpg.example.internal:5433/freightpay?sslmode=require");

    assertThat(connection.getJdbcUrl())
        .isEqualTo("jdbc:postgresql://dpg.example.internal:5433/freightpay?sslmode=require");
    assertThat(connection.getUsername()).isEqualTo("freight+pay");
    assertThat(connection.getPassword()).isEqualTo("p@ss:word");
  }

  @Test
  void usesThePostgresDefaultPort() {
    RenderDatabaseConnection connection =
        RenderDatabaseConnection.parse("postgres://freightpay:secret@db.internal/freightpay");

    assertThat(connection.getJdbcUrl()).isEqualTo("jdbc:postgresql://db.internal:5432/freightpay");
  }

  @Test
  void rejectsMissingAndMalformedValues() {
    assertThatThrownBy(() -> RenderDatabaseConnection.parse(" "))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("DATABASE_URL is required");
    assertThatThrownBy(() -> RenderDatabaseConnection.parse("mysql://user:pass@db/freightpay"))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("DATABASE_URL must use the postgresql scheme");
    assertThatThrownBy(() -> RenderDatabaseConnection.parse("postgresql://db.internal/freightpay"))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("DATABASE_URL must include a username and password");
    assertThatThrownBy(() -> RenderDatabaseConnection.parse("postgresql://user:pass@db.internal"))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("DATABASE_URL must include a host and database");
  }
}
