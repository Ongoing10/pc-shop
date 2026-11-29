package com.pcshop.catalog;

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
                .importPackages("com.pcshop.catalog");
    }

    /** Domain là Java thuần: không framework, không Mongo/BSON, không hợp đồng API / Kafka. */
    @Test
    void domainIsPureJava() {
        noClasses().that().resideInAPackage("..catalog.domain..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "io.quarkus..", "jakarta..", "org.bson..", "com.mongodb..", "org.eclipse..", "io.smallrye..",
                        "com.fasterxml..", "com.pcshop.contracts..", "com.pcshop.events..", "com.pcshop.excel..",
                        "com.pcshop.common..", "..catalog.application..", "..catalog.adapter..", "..catalog.config..")
                .check(classes);
    }

    /** Application chỉ biết port; Mongo, Kafka, Excel là việc của adapter. */
    @Test
    void applicationDoesNotKnowAdapters() {
        noClasses().that().resideInAPackage("..catalog.application..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "..catalog.adapter..", "..catalog.config..", "org.bson..", "com.mongodb..",
                        "io.quarkus.mongodb..", "org.eclipse.microprofile.reactive..", "io.smallrye.reactive..",
                        "com.pcshop.events..", "com.pcshop.excel..")
                .check(classes);
    }

    /** Adapter vào (REST, Excel, Kafka consumer) gọi use case, không gọi thẳng adapter ra. */
    @Test
    void inboundAdaptersGoThroughApplication() {
        noClasses().that().resideInAPackage("..catalog.adapter.in..")
                .should().dependOnClassesThat().resideInAPackage("..catalog.adapter.out..")
                .check(classes);
    }
}
