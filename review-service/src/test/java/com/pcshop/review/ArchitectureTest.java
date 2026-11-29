package com.pcshop.review;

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
                .importPackages("com.pcshop.review");
    }

    @Test
    void domainIsPureJava() {
        noClasses().that().resideInAPackage("..review.domain..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "org.springframework..", "reactor..", "org.bson..", "com.fasterxml..", "jakarta..",
                        "com.pcshop.contracts..", "com.pcshop.events..", "..review.application..", "..review.adapter..")
                .check(classes);
    }

    /** Application chỉ biết port; Mongo, Kafka, WebClient là việc của adapter. */
    @Test
    void applicationDoesNotKnowAdapters() {
        noClasses().that().resideInAPackage("..review.application..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "..review.adapter..", "org.springframework.data..", "org.springframework.kafka..",
                        "org.springframework.web..", "org.bson..", "com.pcshop.events..")
                .check(classes);
    }

    @Test
    void inboundAdaptersGoThroughApplication() {
        noClasses().that().resideInAPackage("..review.adapter.in..")
                .should().dependOnClassesThat().resideInAPackage("..review.adapter.out..")
                .check(classes);
    }
}
