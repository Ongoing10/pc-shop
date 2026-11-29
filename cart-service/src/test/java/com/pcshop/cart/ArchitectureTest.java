package com.pcshop.cart;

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
                .importPackages("com.pcshop.cart");
    }

    @Test
    void domainIsPureJava() {
        noClasses().that().resideInAPackage("..cart.domain..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "org.springframework..", "reactor..", "com.fasterxml..", "jakarta..", "com.pcshop.contracts..",
                        "com.pcshop.common..", "..cart.application..", "..cart.adapter..")
                .check(classes);
    }

    /** Application chỉ biết port; Redis, WebClient là việc của adapter. */
    @Test
    void applicationDoesNotKnowAdapters() {
        noClasses().that().resideInAPackage("..cart.application..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "..cart.adapter..", "org.springframework.data..", "org.springframework.web..")
                .check(classes);
    }

    @Test
    void inboundAdaptersGoThroughApplication() {
        noClasses().that().resideInAPackage("..cart.adapter.in..")
                .should().dependOnClassesThat().resideInAPackage("..cart.adapter.out..")
                .check(classes);
    }
}
