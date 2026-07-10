package com.freightpay.bootstrap.infra.render;

import static org.assertj.core.api.Assertions.assertThat;

import com.zaxxer.hikari.HikariDataSource;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

class RenderDataSourceConfigurationTest {

  private static final String USERNAME = "freight+pay";
  private static final String PASSWORD = "p@ss:word";
  private static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer(DockerImageName.parse("postgres:17-alpine"))
          .withDatabaseName("freightpay")
          .withUsername(USERNAME)
          .withPassword(PASSWORD);

  @BeforeAll
  static void startPostgres() {
    POSTGRES.start();
  }

  @AfterAll
  static void stopPostgres() {
    POSTGRES.stop();
  }

  @Test
  void createsTheBoundedRenderConnectionPool() throws Exception {
    String databaseUrl =
        "postgresql://"
            + encode(USERNAME)
            + ":"
            + encode(PASSWORD)
            + "@"
            + POSTGRES.getHost()
            + ":"
            + POSTGRES.getFirstMappedPort()
            + "/freightpay";

    try (HikariDataSource dataSource =
        (HikariDataSource) new RenderDataSourceConfiguration().renderDataSource(databaseUrl)) {
      assertThat(dataSource.getJdbcUrl())
          .isEqualTo(
              "jdbc:postgresql://"
                  + POSTGRES.getHost()
                  + ":"
                  + POSTGRES.getFirstMappedPort()
                  + "/freightpay");
      assertThat(dataSource.getUsername()).isEqualTo(USERNAME);
      assertThat(dataSource.getMaximumPoolSize()).isEqualTo(5);
      assertThat(dataSource.getMinimumIdle()).isEqualTo(1);
      assertThat(dataSource.getPoolName()).isEqualTo("freightpay-render");
      assertThat(dataSource.getConnection().isValid(1)).isTrue();
    }
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
  }
}
