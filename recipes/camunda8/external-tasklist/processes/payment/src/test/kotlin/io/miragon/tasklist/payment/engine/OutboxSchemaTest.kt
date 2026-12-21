package io.miragon.tasklist.payment.engine

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.core.io.ClassPathResource

/** Flyway creates the tables of the outbox library, so an update of the library that changes them needs a new migration. */
class OutboxSchemaTest {

    @Test
    fun `the migration is the library's own script`() {
        assertThat(script("db/migration/V2__create_outbox.sql")).isEqualTo(script("schema/postgres/outbox-tables.sql"))
    }

    private fun script(path: String) = ClassPathResource(path).getContentAsString(Charsets.UTF_8)
}
