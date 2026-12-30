package io.miragon.miravelo

import org.junit.jupiter.api.Test
import org.springframework.modulith.core.ApplicationModules

/** Each route stays copyable on its own: no module uses another one. */
class ModularityTest {

    @Test
    fun `the modules do not depend on each other`() {
        ApplicationModules.of(MiraveloApplication::class.java).verify()
    }
}
