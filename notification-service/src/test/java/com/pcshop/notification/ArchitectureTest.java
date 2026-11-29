package com.pcshop.notification;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/** Ranh giới của kiến trúc hexagonal (docs/ddd-migration.md mục 5): test lỗi nếu vi phạm. */
class ArchitectureTest {

    private static JavaClasses classes;

    @BeforeAll
    static void importClasses() {
        classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.pcshop.notification");
    }

    @Test
    void domainIsPureJava() {
        noClasses().that().resideInAPackage("..notification.domain..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "io.quarkus..", "jakarta..", "org.bson..", "com.mongodb..", "com.fasterxml..",
                        "com.pcshop.contracts..", "com.pcshop.events..", "..notification.application..",
                        "..notification.adapter..")
                .check(classes);
    }

    /** Application chỉ biết port; Mongo, SSE, mailer, Kafka là việc của adapter. */
    @Test
    void applicationDoesNotKnowAdapters() {
        noClasses().that().resideInAPackage("..notification.application..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "..notification.adapter..", "org.bson..", "com.mongodb..", "io.quarkus.mongodb..",
                        "io.quarkus.mailer..", "jakarta.ws.rs..", "com.pcshop.events..")
                .check(classes);
    }

    @Test
    void inboundAdaptersGoThroughApplication() {
        noClasses().that().resideInAPackage("..notification.adapter.in..")
                .should().dependOnClassesThat().resideInAPackage("..notification.adapter.out..")
                .check(classes);
    }
}
