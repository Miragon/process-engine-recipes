import io.miragon.bpmn.adapter.GenerateBpmnModelsTask
import io.miragon.bpmn.domain.shared.OutputLanguage
import io.miragon.bpmn.domain.shared.ProcessEngine

plugins {
    java
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.bpmn.to.code)
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

// CIB seven 3.0 brings com.sun.xml.bind next to Spring Boot's org.glassfish.jaxb, and bootJar fails on their duplicate jaxb-core jar.
// Drop this once the CIB seven starter no longer depends on com.sun.xml.bind.
configurations.runtimeClasspath {
    exclude(group = "com.sun.xml.bind")
}

dependencies {
    implementation(platform(libs.spring.boot.dependencies))
    implementation(platform(libs.cibseven.bom))
    implementation(libs.cibseven.starter.webapp)
    implementation(libs.cibseven.starter.rest)
    implementation(libs.spring.boot.starter.jdbc)
    runtimeOnly(libs.h2)

    testImplementation(platform(libs.spring.boot.dependencies))
    testImplementation(platform(libs.cibseven.bom))
    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.cibseven.bpm.assert)
}

tasks.named("generateBpmnModelApi", GenerateBpmnModelsTask::class) {
    baseDir = "."
    filePattern = "src/main/resources/*.bpmn"
    outputFolderPath = "src/main/java"
    packagePath = "io.miragon.miravelo.workshop.process"
    outputLanguage = OutputLanguage.JAVA
    processEngine = ProcessEngine.CAMUNDA_7
}

tasks.compileJava {
    dependsOn("generateBpmnModelApi")
}

tasks.test {
    useJUnitPlatform()
}

tasks.bootJar {
    archiveFileName = "user-task-forms.jar"
}
