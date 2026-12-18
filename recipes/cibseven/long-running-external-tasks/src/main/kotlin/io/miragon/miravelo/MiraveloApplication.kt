package io.miragon.miravelo

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.boot.runApplication

/**
 * MiraVelo as one deployable with one application module per domain: `identity`, `creditcheck` and `contract` each
 * show one way to run external task work that takes longer than the lock, `simulatedsystems` stands in for the
 * systems around them. The modules do not use each other; `ModularityTest` checks that.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
class MiraveloApplication

fun main(args: Array<String>) {
    runApplication<MiraveloApplication>(*args)
}
