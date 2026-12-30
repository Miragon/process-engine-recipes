package io.miragon.miravelo.formsbackendvalidation.generator.code;

import io.miragon.miravelo.formsbackendvalidation.generator.FormContractException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Writes the generated sources into the package folder below a source root, replacing what was there before. */
public final class SourceWriter {

    private static final String JAVA_EXTENSION = ".java";

    private SourceWriter() {}

    public static void write(final List<GeneratedSource> sources, final Path sourceRoot, final String packageName) {
        final Path packageDir = sourceRoot.resolve(packageName.replace('.', '/'));
        try {
            deleteTree(packageDir);
            Files.createDirectories(packageDir);
            for (final GeneratedSource source : sources) {
                Files.writeString(
                        packageDir.resolve(source.className() + JAVA_EXTENSION),
                        source.content(),
                        StandardCharsets.UTF_8);
            }
        } catch (final IOException e) {
            throw new FormContractException("Cannot write the generated sources to " + packageDir, e);
        }
    }

    private static void deleteTree(final Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(dir)) {
            for (final Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(path);
            }
        }
    }
}
