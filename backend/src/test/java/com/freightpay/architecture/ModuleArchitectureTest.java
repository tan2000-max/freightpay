package com.freightpay.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.freightpay.common.repository.FreightPayRepository;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.springframework.data.jpa.repository.JpaRepository;

@AnalyzeClasses(packages = "com.freightpay", importOptions = ImportOption.DoNotIncludeTests.class)
class ModuleArchitectureTest {

  @ArchTest
  static final ArchRule tenantRepositoriesUseTheTenantAwareBase =
      classes()
          .that()
          .haveSimpleNameEndingWith("Repository")
          .and()
          .areAssignableTo(JpaRepository.class)
          .and()
          .resideOutsideOfPackage("..identity.domain.repository..")
          .should()
          .beAssignableTo(FreightPayRepository.class);

  @ArchTest
  static final ArchRule graphqlControllersDoNotAccessRepositories =
      noClasses()
          .that()
          .resideInAPackage("..infra.graphql..")
          .should()
          .dependOnClassesThat()
          .haveSimpleNameEndingWith("Repository");

  @ArchTest
  static final ArchRule domainEntitiesDoNotDependOnInfrastructure =
      noClasses()
          .that()
          .resideInAPackage("..domain.entity..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("..infra..", "..domain.command..", "..domain.query..");
}
