package com.freightpay.support;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestJwtConfiguration.class)
public abstract class PostgresIntegrationTest {

  private static final PostgreSQLContainer POSTGRES;

  @Autowired private JdbcClient jdbcClient;

  static {
    POSTGRES = new PostgreSQLContainer(DockerImageName.parse("postgres:17-alpine"));
    POSTGRES.start();
  }

  @DynamicPropertySource
  static void postgresProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
  }

  @BeforeEach
  void cleanDatabase() {
    jdbcClient
        .sql("truncate table identity_schema.tenant, identity_schema.app_user cascade")
        .update();
  }
}
