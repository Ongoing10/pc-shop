package com.pcshop.media;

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
                .importPackages("com.pcshop.media");
    }

    @Test
    void domainIsPureJava() {
        noClasses().that().resideInAPackage("..media.domain..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "io.quarkus..", "jakarta..", "org.hibernate..", "com.pcshop.contracts..",
                        "com.pcshop.common..", "..media.application..", "..media.adapter..")
                .check(classes);
    }

    /** Application chỉ biết port; JPA, HTTP, ổ đĩa là việc của adapter. */
    @Test
    void applicationDoesNotKnowAdapters() {
        noClasses().that().resideInAPackage("..media.application..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "..media.adapter..", "jakarta.persistence..", "io.quarkus.hibernate..", "jakarta.ws.rs..",
                        "org.jboss.resteasy..")
                .check(classes);
    }

    @Test
    void inboundAdaptersGoThroughApplication() {
        noClasses().that().resideInAPackage("..media.adapter.in..")
                .should().dependOnClassesThat().resideInAPackage("..media.adapter.out..")
                .check(classes);
    }
}
