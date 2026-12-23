package io.miragon.miravelo.templates.openapi.template;

import com.fasterxml.jackson.core.util.DefaultIndenter;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.core.util.Separators;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.miragon.miravelo.templates.openapi.TemplateGenerationException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.stream.Stream;

/**
 * Writes templates as pretty-printed JSON files, versions them by content and removes the files of operations that
 * are no longer configured.
 *
 * <p>The version of a template rises only when its content changes: the writer compares the new template with the
 * file on disk, both without their {@code version}. Equal content keeps the version of the file, so a build that
 * changes nothing writes the same bytes; changed content gets the version of the file plus one, and a new template
 * starts at 1. The models carry the version in {@code zeebe:modelerTemplateVersion}, so a changed operation shows up
 * as a changed version in the model diff, and an unchanged one does not.
 */
public final class TemplateWriter {

    private static final String JSON_SUFFIX = ".json";
    private static final int FIRST_VERSION = 1;

    private final ObjectMapper mapper = new ObjectMapper();
    private final ObjectWriter writer = mapper.writer(prettyPrinter());

    /** Writes the template to {@code <outputDir>/<templateId>.json} and returns the file. */
    public Path write(final ObjectNode template, final String templateId, final Path outputDir) {
        final Path file = outputDir.resolve(templateId + JSON_SUFFIX);
        try {
            Files.createDirectories(outputDir);
            setVersion(template, file);
            Files.writeString(file, writer.writeValueAsString(template) + "\n", StandardCharsets.UTF_8);
        } catch (final IOException e) {
            throw new TemplateGenerationException("Could not write element template " + file, e);
        }
        return file;
    }

    /** The version of the file when the content is unchanged, its version plus one when it changed, else 1. */
    private void setVersion(final ObjectNode template, final Path file) throws IOException {
        int version = FIRST_VERSION;
        if (Files.isRegularFile(file)) {
            final JsonNode existing = mapper.readTree(file.toFile());
            final int existingVersion = existing.path(TemplateKeys.VERSION).asInt(0);
            version = sameContent(existing, template) ? existingVersion : existingVersion + 1;
        }
        template.put(TemplateKeys.VERSION, Math.max(version, FIRST_VERSION));
        // Keep the field where the generator puts it: right after the id.
        reorderVersion(template);
    }

    private static boolean sameContent(final JsonNode existing, final ObjectNode template) {
        if (!(existing instanceof ObjectNode existingObject)) {
            return false;
        }
        final ObjectNode left = existingObject.deepCopy();
        final ObjectNode right = template.deepCopy();
        left.remove(TemplateKeys.VERSION);
        right.remove(TemplateKeys.VERSION);
        return left.equals(right);
    }

    private static void reorderVersion(final ObjectNode template) {
        final ObjectNode copy = template.deepCopy();
        template.removeAll();
        copy.properties().forEach(entry -> {
            if (!TemplateKeys.VERSION.equals(entry.getKey())) {
                template.set(entry.getKey(), entry.getValue());
            }
            if (TemplateKeys.ID.equals(entry.getKey())) {
                template.set(TemplateKeys.VERSION, copy.get(TemplateKeys.VERSION));
            }
        });
    }

    /**
     * Deletes every {@code *.json} directly in the directory that is not one of the given files: the output directory
     * of a vendor holds generated templates only, so a template of an operation that left the config disappears.
     */
    public static void removeOthers(final Path directory, final Collection<Path> keep) {
        if (!Files.isDirectory(directory)) {
            return;
        }
        try (Stream<Path> files = Files.list(directory)) {
            for (final Path file : files.filter(f -> f.toString().endsWith(JSON_SUFFIX))
                    .filter(f -> !keep.contains(f))
                    .toList()) {
                Files.delete(file);
            }
        } catch (final IOException e) {
            throw new TemplateGenerationException("Could not clear element templates in " + directory, e);
        }
    }

    /** 2-space indent, {@code "key": value} and one array element per line, matching hand-written templates. */
    private static DefaultPrettyPrinter prettyPrinter() {
        final DefaultIndenter indenter = new DefaultIndenter("  ", "\n");
        final Separators separators =
                Separators.createDefaultInstance().withObjectFieldValueSpacing(Separators.Spacing.AFTER);
        final DefaultPrettyPrinter printer = new DefaultPrettyPrinter(separators);
        printer.indentObjectsWith(indenter);
        printer.indentArraysWith(indenter);
        return printer;
    }
}
