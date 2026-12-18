package io.miragon.miravelo

import com.tngtech.archunit.core.domain.JavaClass
import com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage
import com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage
import com.tngtech.archunit.core.domain.properties.HasName.Predicates.name
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption.DoNotIncludeTests
import com.tngtech.archunit.lang.ArchCondition
import com.tngtech.archunit.lang.ConditionEvents
import com.tngtech.archunit.lang.SimpleConditionEvent
import com.tngtech.archunit.lang.conditions.ArchConditions.haveSimpleNameEndingWith
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods
import com.tngtech.archunit.library.Architectures.layeredArchitecture
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

/**
 * The hexagonal rules of process-engine-blueprints, checked in each route module. `adapter/process` holds the
 * generated Process API and the hand-written variable names, so it stays outside the layers.
 */
class ArchitectureTest {

    private val productionClasses = ClassFileImporter().withImportOption(DoNotIncludeTests()).importPackages(ROOT)

    @ParameterizedTest
    @ValueSource(strings = ["identity", "creditcheck", "contract"])
    fun `dependencies point inward`(module: String) {
        layeredArchitecture().consideringOnlyDependenciesInLayers()
            .layer("Domain").definedBy("$ROOT.$module.domain..")
            .layer("In-Ports").definedBy("$ROOT.$module.application.port.inbound..")
            .layer("Out-Ports").definedBy("$ROOT.$module.application.port.outbound..")
            .layer("Application").definedBy("$ROOT.$module.application.service..")
            .layer("In-Adapters").definedBy("$ROOT.$module.adapter.inbound..")
            .layer("Out-Adapters").definedBy("$ROOT.$module.adapter.outbound..")
            .whereLayer("In-Ports").mayOnlyBeAccessedByLayers("Application", "In-Adapters")
            .whereLayer("Out-Ports").mayOnlyBeAccessedByLayers("Application", "Out-Adapters")
            .whereLayer("Application").mayNotBeAccessedByAnyLayer()
            .whereLayer("In-Adapters").mayNotBeAccessedByAnyLayer()
            .whereLayer("Out-Adapters").mayNotBeAccessedByAnyLayer()
            .whereLayer("Domain").mayNotAccessAnyLayer()
            .ensureAllClassesAreContainedInArchitectureIgnoring("$ROOT.$module.adapter.process..")
            .check(productionClasses.that(resideInAPackage("$ROOT.$module..")))
    }

    @Test
    fun `the domain uses nothing but the language`() {
        classes().that().resideInAPackage("..domain..")
            .should().onlyDependOnClassesThat(resideInAnyPackage("..domain..", *LANGUAGE))
            .check(productionClasses)
    }

    @Test
    fun `the application layer only orchestrates and takes nothing from Spring but @Service and @Transactional`() {
        classes().that().resideInAPackage("..application..")
            .should().onlyDependOnClassesThat(
                resideInAnyPackage("..domain..", "..application..", *LANGUAGE)
                    .or(name("org.springframework.stereotype.Service"))
                    .or(resideInAPackage(TRANSACTION_ANNOTATIONS)),
            )
            .check(productionClasses)
    }

    @Test
    fun `each service owns its transaction and nothing else opens one`() {
        classes().that().resideInAPackage("..application.service..").and().areTopLevelClasses()
            .should().beAnnotatedWith(TRANSACTIONAL)
            .check(productionClasses)
        noClasses().that().resideOutsideOfPackage("..application.service..")
            .should().beAnnotatedWith(TRANSACTIONAL)
            .check(productionClasses)
        noMethods().that().areDeclaredInClassesThat().resideOutsideOfPackage("..application.service..")
            .should().beAnnotatedWith(TRANSACTIONAL)
            .check(productionClasses)
    }

    @Test
    fun `a service implements exactly one use case and uses no other service`() {
        classes().that().resideInAPackage("..application.service..").and().areTopLevelClasses()
            .should(implementExactlyOneUseCase)
            .check(productionClasses)
        classes().that().resideInAPackage("..application.service..").and().areTopLevelClasses()
            .should(useNoOtherService)
            .check(productionClasses)
    }

    @Test
    fun `an inbound adapter calls at most one use case and implements no outbound port`() {
        classes().that().resideInAPackage("..adapter.inbound..").and().areTopLevelClasses()
            .should(callAtMostOneUseCase)
            .check(productionClasses)
        noClasses().that().resideInAPackage("..adapter.inbound..")
            .should().implement(resideInAPackage("..application.port.outbound.."))
            .check(productionClasses)
    }

    @Test
    fun `an outbound adapter never calls a use case`() {
        noClasses().that().resideInAPackage("..adapter.outbound..")
            .should().dependOnClassesThat().resideInAPackage("..application.port.inbound..")
            .check(productionClasses)
    }

    @Test
    fun `each class names its role`() {
        checkNaming("..application.port.inbound..", "UseCase")
        checkNaming("..application.port.outbound..", "Port", "Process", "Repository")
        checkNaming("..application.service..", "Service")
        checkNaming("..adapter.inbound.rest..", "Controller")
        checkNaming("..adapter.inbound.cibseven..", "Worker", "Properties")
        checkNaming("..adapter.outbound..", "Adapter", "Properties")
    }

    @Test
    fun `each file holds one top-level type named like the file`() {
        classes().that().areTopLevelClasses().and().haveSimpleNameNotEndingWith("Kt")
            .should(liveInAFileOfTheirName)
            .check(productionClasses)
    }

    private fun checkNaming(packageIdentifier: String, vararg suffixes: String) {
        classes().that().resideInAPackage(packageIdentifier).and().areTopLevelClasses()
            .should(suffixes.map { haveSimpleNameEndingWith(it) }.reduce { either, or -> either.or(or) })
            .check(productionClasses)
    }

    private companion object {
        const val ROOT = "io.miragon.miravelo"
        const val TRANSACTIONAL = "org.springframework.transaction.annotation.Transactional"

        /** `@Transactional` and the enums its attributes are typed with, `Propagation` and `Isolation`. */
        const val TRANSACTION_ANNOTATIONS = "org.springframework.transaction.annotation"

        /** The language and primitive types, which every layer may use. */
        val LANGUAGE = arrayOf("java..", "kotlin..", "org.jetbrains..", "")

        val implementExactlyOneUseCase = condition("implement exactly one use case") { service ->
            service.interfaces.map { it.toErasure() }.count { it.isUseCase() } == 1
        }

        val useNoOtherService = condition("use no other service") { service ->
            service.directDependenciesFromSelf.map { it.targetClass.topLevelClass() }
                .none { it != service && it.packageName.contains("application.service") }
        }

        val callAtMostOneUseCase = condition("call at most one use case") { adapter ->
            adapter.constructors.flatMap { it.rawParameterTypes }.filter { it.isUseCase() }.toSet().size <= 1
        }

        val liveInAFileOfTheirName = condition("live in a file of their name") { type ->
            type.source.flatMap { it.fileName }.orElse(null) == "${type.simpleName}.kt"
        }

        fun JavaClass.topLevelClass(): JavaClass = enclosingClass.map { it.topLevelClass() }.orElse(this)

        fun JavaClass.isUseCase() = packageName.contains("application.port.inbound")

        fun condition(description: String, holds: (JavaClass) -> Boolean) =
            object : ArchCondition<JavaClass>(description) {
                override fun check(item: JavaClass, events: ConditionEvents) {
                    if (!holds(item)) events.add(SimpleConditionEvent.violated(item, "${item.name} does not $description"))
                }
            }
    }
}
