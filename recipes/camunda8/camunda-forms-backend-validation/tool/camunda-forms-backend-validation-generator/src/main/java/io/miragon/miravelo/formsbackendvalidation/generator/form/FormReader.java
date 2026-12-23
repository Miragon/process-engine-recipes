package io.miragon.miravelo.formsbackendvalidation.generator.form;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.miragon.miravelo.formsbackendvalidation.generator.FormContractException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/** Reads the {@code .form} files below a resource folder. */
public final class FormReader {

    private static final String FORM_EXTENSION = ".form";
    private static final String FORM_ID_PREFIX = "Form_";
    private static final String RESOURCE_SEPARATOR = "/";

    private final ObjectMapper json = new ObjectMapper();

    /**
     * Every form below the folder, sorted by path. The folder is a top-level folder of the classpath
     * ({@code src/main/resources/processes}), so its name starts the resource path of each form.
     */
    public List<FormModel> readAll(final Path formsDir) {
        final List<FormModel> forms =
                formFiles(formsDir).stream().map(file -> read(formsDir, file)).toList();
        final Set<String> formIds = new HashSet<>();
        for (final FormModel form : forms) {
            if (!formIds.add(form.formId())) {
                throw new FormContractException("Two forms share the id " + form.formId());
            }
        }
        return forms;
    }

    private static List<Path> formFiles(final Path formsDir) {
        if (!Files.isDirectory(formsDir)) {
            throw new FormContractException("Forms folder not found: " + formsDir);
        }
        try (Stream<Path> files = Files.walk(formsDir)) {
            return files.filter(Files::isRegularFile)
                    .filter(file -> file.getFileName().toString().endsWith(FORM_EXTENSION))
                    .sorted()
                    .toList();
        } catch (final IOException e) {
            throw new FormContractException("Cannot list the forms below " + formsDir, e);
        }
    }

    private FormModel read(final Path formsDir, final Path file) {
        final JsonNode form = parse(file);
        final String formId = form.path("id").asText("");
        if (!formId.startsWith(FORM_ID_PREFIX) || formId.length() == FORM_ID_PREFIX.length()) {
            throw new FormContractException(file + ": the form id must be Form_<Name>, found '" + formId + "'");
        }
        return new FormModel(formId, resource(formsDir, file), ComponentParser.fields(formId, form.path("components")));
    }

    private JsonNode parse(final Path file) {
        try {
            return json.readTree(file.toFile());
        } catch (final IOException e) {
            throw new FormContractException("Not a readable form: " + file, e);
        }
    }

    private static String resource(final Path formsDir, final Path file) {
        final StringBuilder resource = new StringBuilder(formsDir.getFileName().toString());
        for (final Path part : formsDir.relativize(file)) {
            resource.append(RESOURCE_SEPARATOR).append(part);
        }
        return resource.toString();
    }
}
