package io.miragon.miravelo.templates.openapi.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.miragon.miravelo.templates.openapi.TemplateGenerationException;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GeneratorConfigTest {

    private static final String OPERATION = "getBikeById";

    @TempDir
    Path directory;

    @Test
    void everyKeyIsRead() throws IOException {
        final GeneratorConfig config = load("""
                idPrefix: "CreditCheck-"
                baseUrl: "=camunda.secrets.BASE_URL"
                authentication:
                  type: basic
                  username: "=camunda.secrets.USER"
                  password: "=camunda.secrets.PASSWORD"
                connectionTimeoutInSeconds: 7
                readTimeoutInSeconds: 8
                retryBackoff: "PT5S"
                defaultErrorExpression: |-
                  =if error.code = "404" then bpmnError("UNKNOWN", error.message) else null
                operations:
                  - getBikeById
                """);

        assertThat(config.idPrefix()).isEqualTo("CreditCheck-");
        assertThat(config.baseUrl()).isEqualTo("=camunda.secrets.BASE_URL");
        assertThat(config.authentication())
                .isEqualTo(GeneratorConfig.Authentication.basic("=camunda.secrets.USER", "=camunda.secrets.PASSWORD"));
        assertThat(config.retryBackoff()).isEqualTo("PT5S");
        assertThat(config.connectionTimeoutInSeconds()).isEqualTo(7);
        assertThat(config.readTimeoutInSeconds()).isEqualTo(8);
        assertThat(config.defaultErrorExpression())
                .isEqualTo("=if error.code = \"404\" then bpmnError(\"UNKNOWN\", error.message) else null");
        assertThat(config.operations()).containsExactly(OPERATION);
    }

    @Test
    void absentKeysTakeTheirDefaults() throws IOException {
        final GeneratorConfig config = load("""
                operations: [getBikeById]
                """);

        assertThat(config.idPrefix()).isEmpty();
        assertThat(config.baseUrl()).isEmpty();
        assertThat(config.authentication()).isEqualTo(GeneratorConfig.Authentication.NONE);
        assertThat(config.retryBackoff()).isEqualTo(GeneratorConfig.DEFAULT_RETRY_BACKOFF);
        assertThat(config.connectionTimeoutInSeconds()).isEqualTo(GeneratorConfig.DEFAULT_TIMEOUT_SECONDS);
        assertThat(config.readTimeoutInSeconds()).isEqualTo(GeneratorConfig.DEFAULT_TIMEOUT_SECONDS);
        assertThat(config.defaultErrorExpression()).isEmpty();
    }

    @Test
    void missingOperationsAreRejected() throws IOException {
        final File file = write("idPrefix: \"CreditCheck-\"\n");

        assertThatThrownBy(() -> GeneratorConfig.load(file))
                .isInstanceOf(TemplateGenerationException.class)
                .hasMessageContaining("operations");
    }

    @Test
    void unknownKeysAreRejected() throws IOException {
        final File file = write("""
                retryBackof: "PT5S"
                operations: [getBikeById]
                """);

        assertThatThrownBy(() -> GeneratorConfig.load(file))
                .isInstanceOf(TemplateGenerationException.class)
                .hasMessageContaining("retryBackof");
    }

    @Test
    void theFormerSingleTimeoutIsAnUnknownKey() throws IOException {
        final File file = write("""
                timeoutSeconds: 20
                operations: [getBikeById]
                """);

        assertThatThrownBy(() -> GeneratorConfig.load(file))
                .isInstanceOf(TemplateGenerationException.class)
                .hasMessageContaining("timeoutSeconds");
    }

    @Test
    void retryBackoffMustBeAnIsoDuration() {
        assertThatThrownBy(() -> config("10 seconds", 1, 1, ""))
                .isInstanceOf(TemplateGenerationException.class)
                .hasMessageContaining("10 seconds");
    }

    @Test
    void timeoutsMustNotBeNegative() {
        assertThatThrownBy(() -> config("PT1S", -1, 1, ""))
                .isInstanceOf(TemplateGenerationException.class)
                .hasMessageContaining("connectionTimeoutInSeconds");
        assertThatThrownBy(() -> config("PT1S", 1, -1, ""))
                .isInstanceOf(TemplateGenerationException.class)
                .hasMessageContaining("readTimeoutInSeconds");
    }

    @Test
    void theDefaultErrorExpressionMustBeFeel() {
        assertThatThrownBy(() -> config("PT1S", 1, 1, "if error.code = \"404\" then null else null"))
                .isInstanceOf(TemplateGenerationException.class)
                .hasMessageContaining("defaultErrorExpression");
    }

    private static GeneratorConfig config(
            final String retryBackoff, final int connectionTimeout, final int readTimeout, final String errorExpression) {
        return new GeneratorConfig(
                "",
                "",
                GeneratorConfig.Authentication.NONE,
                retryBackoff,
                connectionTimeout,
                readTimeout,
                errorExpression,
                List.of(OPERATION));
    }

    private GeneratorConfig load(final String yaml) throws IOException {
        return GeneratorConfig.load(write(yaml));
    }

    private File write(final String yaml) throws IOException {
        return Files.writeString(directory.resolve("config.yaml"), yaml).toFile();
    }
}
