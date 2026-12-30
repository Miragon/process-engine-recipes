package io.miragon.miravelo.templates.openapi.cli;

import static io.miragon.miravelo.templates.openapi.TestSpecs.miniSpec;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ElementTemplatesCliTest {

    @TempDir
    Path directory;

    @Test
    void wrongArgumentCountIsRejected() {
        assertThatThrownBy(() -> ElementTemplatesCli.main(new String[] {"openapi"}))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("<openapiDir> <templatesDir>");
    }

    @Test
    void missingConfigIsReported() throws IOException {
        final Path vendor = Files.createDirectories(directory.resolve("openapi/mini"));
        Files.copy(miniSpec().toPath(), vendor.resolve(ElementTemplatesCli.SPEC_FILE));

        assertThatThrownBy(() -> ElementTemplatesCli.main(
                        new String[] {directory.resolve("openapi").toString(), directory.resolve("out").toString()}))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("config file not found");
    }

    @Test
    void everyVendorGetsItsTemplatesAndStaleOnesAreRemoved() throws IOException {
        final Path openapi = vendor("mini");
        final Path output = Files.createDirectories(directory.resolve("out/mini"));
        Files.writeString(output.resolve("Mini-Stale.json"), "{}");

        run(openapi);

        try (var files = Files.list(output)) {
            assertThat(files.map(f -> f.getFileName().toString())).containsExactly("Mini-GetThing.json");
        }
    }

    @Test
    void theVersionRisesOnlyWhenTheContentChanges() throws IOException {
        final Path openapi = vendor("mini");
        final Path template = directory.resolve("out/mini/Mini-GetThing.json");

        run(openapi);
        final String first = Files.readString(template);
        run(openapi);
        final String second = Files.readString(template);

        assertThat(first).contains("\"version\": 1,");
        assertThat(second).isEqualTo(first);

        Files.writeString(openapi.resolve("mini/" + ElementTemplatesCli.CONFIG_FILE), """
                idPrefix: "Mini-"
                retryBackoff: "PT1M"
                operations: [getThing]
                """);
        run(openapi);

        assertThat(Files.readString(template)).contains("\"version\": 2,");
    }

    private void run(final Path openapi) {
        ElementTemplatesCli.main(new String[] {openapi.toString(), directory.resolve("out").toString()});
    }

    private Path vendor(final String name) throws IOException {
        final Path vendor = Files.createDirectories(directory.resolve("openapi").resolve(name));
        Files.copy(miniSpec().toPath(), vendor.resolve(ElementTemplatesCli.SPEC_FILE));
        Files.writeString(vendor.resolve(ElementTemplatesCli.CONFIG_FILE), """
                idPrefix: "Mini-"
                operations: [getThing]
                """);
        return directory.resolve("openapi");
    }
}
