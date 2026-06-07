package com.bharatkrishna.workfloworchestrator;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

@AnalyzeClasses(packages = "com.bharatkrishna.workfloworchestrator", importOptions = ImportOption.DoNotIncludeTests.class)
public class ArchitectureTest {

    @ArchTest
    static final ArchRule layer_dependencies_are_respected = layeredArchitecture()
            .consideringOnlyDependenciesInAnyPackage("com.bharatkrishna.workfloworchestrator..")
            
            // Define layers
            .layer("API").definedBy("..api..")
            .layer("Core").definedBy("..core..")
            .layer("Runtime").definedBy("..runtime..")
            .layer("Infrastructure").definedBy("..infrastructure..")
            .layer("App").definedBy("..config..", "..runner..")

            // Define rules
            // API layer should only depend on Core and Runtime (via interfaces/DTOs)
            .whereLayer("API").mayOnlyBeAccessedByLayers("App")
            
            // Core is the domain layer and should not depend on outer layers
            .whereLayer("Core").mayOnlyBeAccessedByLayers("API", "Runtime", "Infrastructure", "App")
            
            // Runtime implements core interfaces and orchestration logic
            .whereLayer("Runtime").mayOnlyBeAccessedByLayers("API", "Infrastructure", "App")
            
            // Infrastructure implements persistence/external adapters
            .whereLayer("Infrastructure").mayOnlyBeAccessedByLayers("App");

    @ArchTest
    static final ArchRule no_cycles_between_slices = com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices()
            .matching("com.bharatkrishna.workfloworchestrator.(*)..")
            .should().beFreeOfCycles();

    @ArchTest
    static final ArchRule controllers_should_be_in_api_package = classes()
            .that().haveSimpleNameEndingWith("Controller")
            .should().resideInAPackage("..api.controller..");

    @ArchTest
    static final ArchRule services_should_be_in_service_package = classes()
            .that().haveSimpleNameEndingWith("Service")
            .should().resideInAPackage("..service..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule repositories_should_be_in_repository_package = classes()
            .that().haveSimpleNameEndingWith("Repository")
            .and().doNotHaveSimpleName("ExecutionContextRepository")  // Core interface exception - resides in core.context package
            .should().resideInAPackage("..repository..")
            .orShould().resideInAPackage("..persistence..");

    @ArchTest
    static final ArchRule domain_model_should_not_depend_on_spring = noClasses()
            .that().resideInAPackage("..core.model..")
            .should().dependOnClassesThat().resideInAPackage("org.springframework..");
}
