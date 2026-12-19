package io.github.jvpgjava.teamgrando.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RestController;

class HexagonalArchitectureTest {

    private static final String BASE_PACKAGE = "io.github.jvpgjava.teamgrando";
    private static final String ILLEGAL_FIXTURE_PACKAGE =
            "io.github.jvpgjava.teamgrando_archfixture.illegal";

    private static JavaClasses productionClasses;

    static final ArchRule DOMAIN_MUST_BE_PURE_JAVA =
            noClasses()
                    .that()
                    .resideInAPackage("..domain..")
                    .should()
                    .dependOnClassesThat()
                    .resideInAnyPackage(
                            "org.springframework..",
                            "jakarta.persistence..",
                            "org.hibernate..",
                            "jakarta.servlet..",
                            "tools.jackson..",
                            "com.fasterxml.jackson..",
                            "io.swagger..",
                            "org.springdoc..",
                            "..application..",
                            "..adapter..",
                            "..bootstrap..")
                    .allowEmptyShould(true)
                    .because("Domain layer must remain pure Java without framework or adapter I/O");

    static final ArchRule APPLICATION_MUST_NOT_DEPEND_ON_ADAPTERS_OR_WEB =
            noClasses()
                    .that()
                    .resideInAPackage("..application..")
                    .should()
                    .dependOnClassesThat()
                    .resideInAnyPackage(
                            "..adapter..",
                            "..bootstrap..",
                            "jakarta.persistence..",
                            "jakarta.servlet..",
                            "org.springframework.web..",
                            "io.swagger..",
                            "org.springdoc..")
                    .allowEmptyShould(true)
                    .because("Application layer orchestrates use cases via ports, not adapters");

    static final ArchRule COMMON_MUST_BE_FRAMEWORK_FREE =
            noClasses()
                    .that()
                    .resideInAPackage(BASE_PACKAGE + ".common..")
                    .should()
                    .dependOnClassesThat()
                    .resideInAnyPackage(
                            "org.springframework..",
                            "jakarta.persistence..",
                            "jakarta.servlet..",
                            "..bootstrap..",
                            "..adapter..",
                            "..application..",
                            "..domain..")
                    .allowEmptyShould(true)
                    .because("Common package holds only stable framework-free primitives");

    static final ArchRule CONTROLLERS_MUST_FOLLOW_VERSIONED_PACKAGING =
            classes()
                    .that()
                    .areAnnotatedWith(RestController.class)
                    .should()
                    .resideInAnyPackage(
                            "..adapter.in.web.controller.v1..", "..adapter.in.web.controller.v2..")
                    .allowEmptyShould(true)
                    .because(
                            "HTTP controllers must live in versioned adapter/in/web/controller/v1"
                                    + " (or v2)");

    static final ArchRule CONTROLLERS_MUST_BE_THIN_AND_SWAGGER_FREE =
            noClasses()
                    .that()
                    .resideInAPackage("..adapter.in.web.controller..")
                    .should()
                    .dependOnClassesThat()
                    .resideInAnyPackage(
                            "..adapter.out..",
                            "jakarta.persistence..",
                            "org.springframework.data..",
                            "io.swagger.v3.oas.annotations..")
                    .allowEmptyShould(true)
                    .because(
                            "Controllers must be thin, invoke inbound ports only, and keep Swagger"
                                    + " annotations in apidocs/v1 interfaces");

    static final ArchRule SWAGGER_OPERATION_ONLY_IN_APIDOCS =
            methods()
                    .that()
                    .areAnnotatedWith(Operation.class)
                    .should()
                    .beDeclaredInClassesThat()
                    .resideInAPackage("..adapter.in.web.apidocs..")
                    .allowEmptyShould(true)
                    .because("Swagger @Operation annotations belong only in apidocs interfaces");

    static final ArchRule SWAGGER_TAG_ONLY_IN_APIDOCS =
            classes()
                    .that()
                    .areAnnotatedWith(Tag.class)
                    .should()
                    .resideInAPackage("..adapter.in.web.apidocs..")
                    .allowEmptyShould(true)
                    .because("Swagger @Tag annotations belong only in apidocs interfaces");

    static final ArchRule NO_FIELD_INJECTION =
            noFields()
                    .should()
                    .beAnnotatedWith(Autowired.class)
                    .allowEmptyShould(true)
                    .because("Use constructor injection instead of field injection");

    static final ArchRule TOP_LEVEL_PACKAGES_FREE_OF_CYCLES =
            slices().matching(BASE_PACKAGE + ".(*)..").should().beFreeOfCycles();

    @BeforeAll
    static void importProductionClasses() {
        productionClasses =
                new ClassFileImporter()
                        .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                        .importPackages(BASE_PACKAGE);
    }

    @Test
    void productionCodeSatisfiesHexagonalRules() {
        DOMAIN_MUST_BE_PURE_JAVA.check(productionClasses);
        APPLICATION_MUST_NOT_DEPEND_ON_ADAPTERS_OR_WEB.check(productionClasses);
        COMMON_MUST_BE_FRAMEWORK_FREE.check(productionClasses);
        CONTROLLERS_MUST_FOLLOW_VERSIONED_PACKAGING.check(productionClasses);
        CONTROLLERS_MUST_BE_THIN_AND_SWAGGER_FREE.check(productionClasses);
        SWAGGER_OPERATION_ONLY_IN_APIDOCS.check(productionClasses);
        SWAGGER_TAG_ONLY_IN_APIDOCS.check(productionClasses);
        NO_FIELD_INJECTION.check(productionClasses);
        TOP_LEVEL_PACKAGES_FREE_OF_CYCLES.check(productionClasses);
    }

    @Test
    void domainRuleFailsOnIllegalSpringDependencyFixture() {
        JavaClasses illegalFixtureClasses =
                new ClassFileImporter().importPackages(ILLEGAL_FIXTURE_PACKAGE);

        assertThatThrownBy(() -> DOMAIN_MUST_BE_PURE_JAVA.check(illegalFixtureClasses))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("IllegalDomainFixture");
    }

    @Test
    void controllerRuleFailsOnIllegalSwaggerAnnotationFixture() {
        JavaClasses illegalFixtureClasses =
                new ClassFileImporter().importPackages(ILLEGAL_FIXTURE_PACKAGE);

        assertThatThrownBy(() ->
                        CONTROLLERS_MUST_BE_THIN_AND_SWAGGER_FREE.check(illegalFixtureClasses))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("IllegalSwaggerControllerFixture");

        assertThatThrownBy(() -> SWAGGER_OPERATION_ONLY_IN_APIDOCS.check(illegalFixtureClasses))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("IllegalSwaggerControllerFixture");
    }
}
