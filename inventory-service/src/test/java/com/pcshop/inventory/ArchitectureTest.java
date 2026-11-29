package com.pcshop.inventory;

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
                .importPackages("com.pcshop.inventory");
    }

    /** Domain là Java thuần: không framework, không thư viện hạ tầng, không hợp đồng API / Kafka. */
    @Test
    void domainIsPureJava() {
        noClasses().that().resideInAPackage("..inventory.domain..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "io.quarkus..", "jakarta..", "org.hibernate..", "org.eclipse..", "io.smallrye..",
                        "com.fasterxml..", "com.pcshop.contracts..", "com.pcshop.events..", "com.pcshop.excel..",
                        "com.pcshop.common..", "..inventory.application..", "..inventory.adapter..",
                        "..inventory.config..")
                .check(classes);
    }

    /** Application chỉ biết port; JPA, Kafka, REST client, Excel là việc của adapter. */
    @Test
    void applicationDoesNotKnowAdapters() {
        noClasses().that().resideInAPackage("..inventory.application..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "..inventory.adapter..", "..inventory.config..", "jakarta.persistence..", "org.hibernate..",
                        "io.quarkus.hibernate..", "io.quarkus.narayana..", "org.eclipse.microprofile.rest..",
                        "org.eclipse.microprofile.reactive..", "com.pcshop.events..", "com.pcshop.excel..")
                .check(classes);
    }

    /** Adapter vào (REST, Excel, Kafka consumer) gọi use case, không gọi thẳng adapter ra. */
    @Test
    void inboundAdaptersGoThroughApplication() {
        noClasses().that().resideInAPackage("..inventory.adapter.in..")
                .should().dependOnClassesThat().resideInAPackage("..inventory.adapter.out..")
                .check(classes);
    }
}
