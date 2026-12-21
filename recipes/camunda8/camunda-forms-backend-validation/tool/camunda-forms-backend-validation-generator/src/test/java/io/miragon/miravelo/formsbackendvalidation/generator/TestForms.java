package io.miragon.miravelo.formsbackendvalidation.generator;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/** The fixture forms of the tests and helpers to write forms into a temporary folder. */
public final class TestForms {

    public static final String SAMPLE_FORM_ID = "Form_Sample";

    private TestForms() {}

    /** {@code src/test/resources/bpmn}, holding {@code sample/Form_Sample.form}. */
    public static Path fixtureDir() {
        try {
            return Path.of(Objects.requireNonNull(TestForms.class.getResource("/bpmn"))
                    .toURI());
        } catch (final URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A test resource as text. */
    public static String resource(final String path) {
        try {
            return Files.readString(Path.of(
                    Objects.requireNonNull(TestForms.class.getResource(path)).toURI()));
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        } catch (final URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Writes a form with the given components below {@code <root>/bpmn/test/} and returns the {@code bpmn} folder.
     */
    public static Path writeForm(final Path root, final String formId, final String componentsJson) {
        final Path formsDir = root.resolve("bpmn");
        try {
            Files.createDirectories(formsDir.resolve("test"));
            Files.writeString(
                    formsDir.resolve("test").resolve(formId + ".form"),
                    "{\"id\": \"" + formId + "\", \"components\": [" + componentsJson + "]}");
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
        return formsDir;
    }
}
