package com.pcshop.ai;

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
                .importPackages("com.pcshop.ai");
    }

    @Test
    void domainIsPureJava() {
        noClasses().that().resideInAPackage("..ai.domain..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "dev.langchain4j..", "io.quarkus..", "jakarta..", "com.mongodb..", "org.bson..",
                        "com.fasterxml..", "com.pcshop.contracts..", "..ai.application..", "..ai.adapter..")
                .check(classes);
    }

    /** Application chỉ biết port: đổi LLM / vector store / Mongo không đụng tới use case. */
    @Test
    void applicationDoesNotKnowAdapters() {
        noClasses().that().resideInAPackage("..ai.application..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "..ai.adapter..", "dev.langchain4j..", "io.quarkiverse..", "com.mongodb..", "org.bson..",
                        "javax.sql..", "jakarta.ws.rs..", "org.eclipse.microprofile.rest..")
                .check(classes);
    }

    @Test
    void inboundAdaptersGoThroughApplication() {
        noClasses().that().resideInAPackage("..ai.adapter.in..")
                .should().dependOnClassesThat().resideInAPackage("..ai.adapter.out..")
                .check(classes);
    }
}
