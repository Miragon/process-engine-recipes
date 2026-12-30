package io.miragon.miravelo.leasing.adapter.inbound.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * Writes the OpenAPI spec of the API to {@code target/openapi.json}, where the frontend build generates its client from
 * it. The spec is never committed: a changed controller changes the client in the same build.
 */
class OpenApiSpecTest extends WebTest {

    static final Path SPEC = Path.of("target", "openapi.json");

    @Test
    void writesTheSpecWithEveryOperation() throws Exception {
        final String spec = mvc.perform(get("/v3/api-docs").with(user("build")))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        Files.createDirectories(SPEC.getParent());
        Files.writeString(SPEC, spec);

        assertThat(spec)
                .contains("\"operationId\":\"currentUser\"")
                .contains("\"operationId\":\"listTasks\"")
                .contains("\"operationId\":\"getTaskForm\"")
                .contains("\"operationId\":\"submitTaskForm\"")
                .contains("\"operationId\":\"getApplicationForm\"")
                .contains("\"operationId\":\"startApplication\"")
                .contains("\"operationId\":\"listApplications\"")
                .contains("\"Problem\"")
                .contains("\"Violation\"");
    }
}
