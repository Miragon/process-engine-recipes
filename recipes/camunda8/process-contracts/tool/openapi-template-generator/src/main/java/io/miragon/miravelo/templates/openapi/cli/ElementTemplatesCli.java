package io.miragon.miravelo.templates.openapi.cli;

import io.miragon.miravelo.templates.openapi.ElementTemplateGenerator;
import io.miragon.miravelo.templates.openapi.TemplateGenerationException;
import io.miragon.miravelo.templates.openapi.config.GeneratorConfig;
import io.miragon.miravelo.templates.openapi.template.TemplateWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * Entry point: {@code ElementTemplatesCli <openapiDir> <templatesDir>}.
 *
 * <p>Every directory directly below {@code openapiDir} with an {@code openapi.yaml} is one vendor, a standard system
 * known only by its spec; other directories are skipped. Its {@code openapi.yaml} is the spec the vendor publishes,
 * its {@code element-templates.config.yaml} the operations the processes call. The templates of a vendor go to
 * {@code <templatesDir>/<vendor>/}; files of operations that are no longer configured are removed.
 */
public final class ElementTemplatesCli {

    public static final String SPEC_FILE = "openapi.yaml";
    public static final String CONFIG_FILE = "element-templates.config.yaml";
    private static final int EXPECTED_ARGUMENTS = 2;

    private ElementTemplatesCli() {}

    public static void main(final String[] args) {
        if (args.length != EXPECTED_ARGUMENTS) {
            throw new IllegalArgumentException("Expected arguments: <openapiDir> <templatesDir>");
        }
        final Path openapiDir = Path.of(args[0]);
        final Path templatesDir = Path.of(args[1]);
        if (!Files.isDirectory(openapiDir)) {
            throw new IllegalArgumentException("OpenAPI directory not found: " + openapiDir);
        }
        final List<Path> vendors = vendors(openapiDir);
        if (vendors.isEmpty()) {
            throw new IllegalArgumentException("No vendor directory with " + SPEC_FILE + " below " + openapiDir);
        }
        final ElementTemplateGenerator generator = new ElementTemplateGenerator();
        for (final Path vendor : vendors) {
            final Path config = existingFile(vendor.resolve(CONFIG_FILE), "config file");
            final Path outputDir = templatesDir.resolve(vendor.getFileName().toString());
            final List<Path> written =
                    generator.generate(vendor.resolve(SPEC_FILE).toFile(), GeneratorConfig.load(config.toFile()), outputDir);
            TemplateWriter.removeOthers(outputDir, written);
        }
    }

    /** The vendor directories, sorted so that every run generates in the same order. */
    private static List<Path> vendors(final Path openapiDir) {
        try (Stream<Path> entries = Files.list(openapiDir)) {
            return entries.filter(Files::isDirectory)
                    .filter(dir -> Files.isRegularFile(dir.resolve(SPEC_FILE)))
                    .sorted()
                    .toList();
        } catch (final IOException e) {
            throw new TemplateGenerationException("Could not list " + openapiDir, e);
        }
    }

    private static Path existingFile(final Path file, final String description) {
        if (!Files.isRegularFile(file)) {
            throw new IllegalArgumentException(description + " not found: " + file);
        }
        return file;
    }
}
