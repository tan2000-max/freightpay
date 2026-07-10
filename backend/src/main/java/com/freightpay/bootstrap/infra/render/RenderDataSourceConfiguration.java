package com.freightpay.bootstrap.infra.render;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration(proxyBeanMethods = false)
@Profile("render")
public class RenderDataSourceConfiguration {

  @Bean
  DataSource renderDataSource(@Value("${DATABASE_URL}") String databaseUrl) {
    RenderDatabaseConnection connection = RenderDatabaseConnection.parse(databaseUrl);
    HikariConfig config = new HikariConfig();
    config.setJdbcUrl(connection.getJdbcUrl());
    config.setUsername(connection.getUsername());
    config.setPassword(connection.getPassword());
    config.setMaximumPoolSize(5);
    config.setMinimumIdle(1);
    config.setPoolName("freightpay-render");
    return new HikariDataSource(config);
  }
}
