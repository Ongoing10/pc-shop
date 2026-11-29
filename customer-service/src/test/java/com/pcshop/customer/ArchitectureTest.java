package com.pcshop.customer;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Ranh giới của kiến trúc hexagonal (docs/ddd-migration.md mục 5): test lỗi nếu vi phạm.
 * <pre>
 * adapter ──► application ──► domain ──► shared-kernel
 * </pre>
 */
class ArchitectureTest {

    private static JavaClasses classes;

    @BeforeAll
    static void importClasses() {
        classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.pcshop.customer");
    }

    @Test
    void domainIsPureJava() {
        noClasses().that().resideInAPackage("..customer.domain..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "io.quarkus..", "jakarta..", "org.hibernate..", "org.eclipse..", "com.fasterxml..",
                        "com.pcshop.contracts..", "com.pcshop.common..", "..customer.application..",
                        "..customer.adapter..")
                .check(classes);
    }

    /** Application chỉ biết port; JPA, Keycloak REST client, file JSON danh mục là việc của adapter. */
    @Test
    void applicationDoesNotKnowAdapters() {
        noClasses().that().resideInAPackage("..customer.application..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "..customer.adapter..", "jakarta.persistence..", "org.hibernate..", "io.quarkus.hibernate..",
                        "org.eclipse.microprofile.rest..", "jakarta.ws.rs..")
                .check(classes);
    }

    @Test
    void inboundAdaptersGoThroughApplication() {
        noClasses().that().resideInAPackage("..customer.adapter.in..")
                .should().dependOnClassesThat().resideInAPackage("..customer.adapter.out..")
                .check(classes);
    }
}
