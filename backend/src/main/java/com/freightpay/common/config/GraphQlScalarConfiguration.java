package com.freightpay.common.config;

import graphql.GraphQLContext;
import graphql.execution.CoercedVariables;
import graphql.language.Value;
import graphql.scalars.ExtendedScalars;
import graphql.schema.Coercing;
import graphql.schema.GraphQLScalarType;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Locale;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.graphql.execution.RuntimeWiringConfigurer;

@Configuration(proxyBeanMethods = false)
public class GraphQlScalarConfiguration {

  @Bean
  RuntimeWiringConfigurer freightPayScalars() {
    return builder ->
        builder
            .scalar(ExtendedScalars.GraphQLBigDecimal)
            .scalar(ExtendedScalars.Date)
            .scalar(dateTimeScalar())
            .scalar(ExtendedScalars.GraphQLLong);
  }

  @SuppressWarnings("unchecked")
  private GraphQLScalarType dateTimeScalar() {
    Coercing<Object, Object> delegate =
        (Coercing<Object, Object>) ExtendedScalars.DateTime.getCoercing();
    return GraphQLScalarType.newScalar(ExtendedScalars.DateTime)
        .coercing(
            new Coercing<>() {
              @Override
              public Object serialize(Object input, GraphQLContext graphQLContext, Locale locale) {
                Object value =
                    input instanceof Instant instant ? instant.atOffset(ZoneOffset.UTC) : input;
                return delegate.serialize(value, graphQLContext, locale);
              }

              @Override
              public Object parseValue(Object input, GraphQLContext graphQLContext, Locale locale) {
                return delegate.parseValue(input, graphQLContext, locale);
              }

              @Override
              public Object parseLiteral(
                  Value<?> input,
                  CoercedVariables variables,
                  GraphQLContext graphQLContext,
                  Locale locale) {
                return delegate.parseLiteral(input, variables, graphQLContext, locale);
              }

              @Override
              public Value<?> valueToLiteral(
                  Object input, GraphQLContext graphQLContext, Locale locale) {
                return delegate.valueToLiteral(input, graphQLContext, locale);
              }
            })
        .build();
  }
}
