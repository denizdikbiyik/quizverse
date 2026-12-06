package com.quizverse.leaderboard;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Architecture rules checked on every build (ArchUnit, run as ordinary JUnit tests). They turn the design
 * decisions of the report into executable tests: no shared code between services, and a layered service
 * (api -> app -> domain) where the domain model does not know the web or messaging layer.
 */
@DisplayName("Mimari kurallar (leaderboard)")
class ArchitectureTest {

    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.quizverse.leaderboard");

    @Test
    @DisplayName("Başka bir servisin paketine bağımlılık yok")
    void noDependencyOnOtherServices() {
        noClasses().should().dependOnClassesThat().resideInAnyPackage("com.quizverse.gateway..", "com.quizverse.user..", "com.quizverse.catalog..", "com.quizverse.discovery..", "com.quizverse.attempt..", "com.quizverse.wallet..", "com.quizverse.payment..", "com.quizverse.engagement..", "com.quizverse.audit..")
                .because("services talk over HTTP/Kafka only; shared code lives in quiz-chassis")
                .check(CLASSES);
    }

    @Test
    @DisplayName("domain katmanı app ve api katmanlarına bağlı değil")
    void domainDoesNotDependOnOuterLayers() {
        noClasses().that().resideInAPackage("..leaderboard.domain..")
                .should().dependOnClassesThat().resideInAnyPackage("..leaderboard.app..", "..leaderboard.api..")
                .allowEmptyShould(true)
                .check(CLASSES);
    }

    @Test
    @DisplayName("domain katmanı web, Kafka ve RabbitMQ sınıflarını kullanmıyor")
    void domainIsFreeOfWebAndMessaging() {
        noClasses().that().resideInAPackage("..leaderboard.domain..")
                .should().dependOnClassesThat().resideInAnyPackage("org.springframework.web..", "org.springframework.kafka..", "org.springframework.amqp..")
                .allowEmptyShould(true)
                .check(CLASSES);
    }

    @Test
    @DisplayName("Controller sınıfları api paketindedir")
    void controllersLiveInApi() {
        classes().that().haveSimpleNameEndingWith("Controller")
                .should().resideInAPackage("..leaderboard.api..")
                .allowEmptyShould(true)
                .check(CLASSES);
    }

    @Test
    @DisplayName("api katmanı repository kullanmıyor")
    void apiDoesNotUseRepositoriesDirectly() {
        noClasses().that().resideInAPackage("..leaderboard.api..")
                .should().dependOnClassesThat().haveSimpleNameEndingWith("Repository")
                .allowEmptyShould(true)
                .because("controllers go through the application service (transaction + business rules)")
                .check(CLASSES);
    }
}
