package com.pcshop.ordering;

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
                .importPackages("com.pcshop.ordering");
    }

    /** Domain là Java thuần: không framework, không thư viện hạ tầng, không hợp đồng API / Kafka. */
    @Test
    void domainIsPureJava() {
        noClasses().that().resideInAPackage("..ordering.domain..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "org.springframework..", "reactor..", "io.r2dbc..", "com.fasterxml..", "jakarta..",
                        "org.apache.kafka..", "com.pcshop.contracts..", "com.pcshop.events..", "com.pcshop.excel..",
                        "..ordering.application..", "..ordering.adapter..", "..ordering.config..")
                .check(classes);
    }

    /** Application chỉ biết port, không biết adapter nào hiện thực chúng; integration event là việc của adapter. */
    @Test
    void applicationDoesNotKnowAdapters() {
        noClasses().that().resideInAPackage("..ordering.application..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "..ordering.adapter..", "..ordering.config..", "io.r2dbc..", "org.springframework.data..",
                        "org.springframework.web..", "org.springframework.kafka..", "com.pcshop.events..",
                        "com.pcshop.excel..")
                .check(classes);
    }

    /** Adapter vào (web, Kafka listener, job) gọi use case, không gọi thẳng adapter ra (DB, HTTP client, outbox). */
    @Test
    void inboundAdaptersGoThroughApplication() {
        noClasses().that().resideInAPackage("..ordering.adapter.in..")
                .should().dependOnClassesThat().resideInAPackage("..ordering.adapter.out..")
                .check(classes);
    }
}
