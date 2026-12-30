import io.miragon.bpmn.adapter.GenerateBpmnModelsTask
import io.miragon.bpmn.domain.shared.OutputLanguage
import io.miragon.bpmn.domain.shared.ProcessEngine

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.spring)
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.bpmn.to.code)
}

kotlin {
    jvmToolchain(21)
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(platform(libs.spring.boot.dependencies))
    implementation(platform(libs.cibseven.bom))
    implementation(libs.cibseven.starter.rest)
    implementation(libs.cibseven.starter.external.task.client)
    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.jdbc)
    implementation(libs.jackson.module.kotlin)
    implementation(libs.kotlin.reflect)
    implementation(libs.bpmn.to.code.runtime)
    runtimeOnly(libs.h2)

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.awaitility.kotlin)
    testImplementation(libs.archunit)
    testImplementation(platform(libs.spring.modulith.bom))
    testImplementation(libs.spring.modulith.starter.test)
}

// One Process API per module, each generated from its own model into the module's adapter/process package.
// The APIs (element ids, topics, messages) are committed; never edit them by hand.
fun generateProcessApi(taskName: String, model: String, module: String) =
    tasks.register<GenerateBpmnModelsTask>(taskName) {
        baseDir = projectDir.toString()
        filePattern = "src/main/resources/bpmn/$model"
        outputFolderPath = "$projectDir/src/main/kotlin"
        packagePath = "io.miragon.miravelo.$module.adapter.process"
        outputLanguage = OutputLanguage.KOTLIN
        processEngine = ProcessEngine.CAMUNDA_7
    }

val generateIdentityProcessApi = generateProcessApi("generateIdentityProcessApi", "identity-verification.bpmn", "identity")
val generateCreditCheckProcessApi = generateProcessApi("generateCreditCheckProcessApi", "credit-check.bpmn", "creditcheck")
val generateContractProcessApi = generateProcessApi("generateContractProcessApi", "contract-document.bpmn", "contract")

tasks.compileKotlin {
    dependsOn(generateIdentityProcessApi, generateCreditCheckProcessApi, generateContractProcessApi)
}

tasks.test {
    useJUnitPlatform()
}
