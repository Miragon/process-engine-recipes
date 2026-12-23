package io.miragon.miravelo.leasing;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption.DoNotIncludeTests;
import org.junit.jupiter.api.Test;

class ArchitectureTest {

    private final JavaClasses productionClasses = new ClassFileImporter()
            .withImportOption(new DoNotIncludeTests())
            .importPackagesOf(BikeLeasingApplication.class);

    @Test
    void onlyTheHistoryAdapterUsesEngineImplClasses() {
        noClasses().that().resideOutsideOfPackage("..adapter.inbound.cibseven.history..")
                .should().dependOnClassesThat().resideInAPackage("org.cibseven.bpm.engine.impl..")
                .because("engine impl classes are internal and can change with any engine version; "
                        + "use the public engine API instead or move the code to adapter.inbound.cibseven.history")
                .check(productionClasses);
    }
}
