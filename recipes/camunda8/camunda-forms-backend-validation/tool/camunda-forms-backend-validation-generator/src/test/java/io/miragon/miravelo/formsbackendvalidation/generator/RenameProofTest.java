package io.miragon.miravelo.formsbackendvalidation.generator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.annotation.JsonValue;
import io.miragon.miravelo.formsbackendvalidation.generator.cli.FormsBackendValidationCli;
import io.miragon.miravelo.formsbackendvalidation.generator.code.ContractSources;
import io.miragon.miravelo.formsbackendvalidation.generator.code.SourceWriter;
import io.miragon.miravelo.formsbackendvalidation.generator.form.FormReader;
import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormDefinition;
import java.io.File;
import java.io.IOException;
import java.io.StringWriter;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The problem this recipe solves, as a test: rename the option {@code approve} to {@code approved} in the form, and the
 * build must break in three places, not stay green. The lock check names the form, the gateway check names the flow
 * that still compares the old value, and a class that uses the old enum constant no longer compiles.
 */
class RenameProofTest {

    private static final String FORM_FILE = "Form_CheckCreditRating.form";
    private static final String PACKAGE = "com.example.forms";

    @TempDir
    Path tempDir;

    private Path resourcesDir;
    private Path lock;

    @BeforeEach
    void copyFixtureAndLockIt() throws IOException {
        resourcesDir = Files.createDirectories(tempDir.resolve("bpmn"));
        for (final String file : List.of(FORM_FILE, "credit-check.bpmn")) {
            Files.writeString(resourcesDir.resolve(file), TestForms.resource("/rename/" + file));
        }
        lock = tempDir.resolve("contracts.lock.json");
        FormsBackendValidationCli.main(new String[] {"update-lock", resourcesDir.toString(), lock.toString()});
    }

    @Test
    void theUntouchedFormPassesEveryCheck() throws IOException {
        FormsBackendValidationCli.main(new String[] {"verify-lock", resourcesDir.toString(), lock.toString()});
        final Path sources = tempDir.resolve("generated");
        FormsBackendValidationCli.main(new String[] {"generate", resourcesDir.toString(), sources.toString(), PACKAGE});

        assertThat(compileWithUsage(sources)).isEmpty();
    }

    @Test
    void aRenamedOptionBreaksTheLock() throws IOException {
        renameApprove();

        assertThatThrownBy(() -> FormsBackendValidationCli.main(
                        new String[] {"verify-lock", resourcesDir.toString(), lock.toString()}))
                .isInstanceOf(FormContractException.class)
                .hasMessageContaining("Form_CheckCreditRating: contract changed");
    }

    @Test
    void aRenamedOptionBreaksTheGatewayCheck() throws IOException {
        renameApprove();
        final Path sources = tempDir.resolve("generated");

        assertThatThrownBy(() -> FormsBackendValidationCli.main(
                        new String[] {"generate", resourcesDir.toString(), sources.toString(), PACKAGE}))
                .isInstanceOf(FormContractException.class)
                .hasMessageContaining("flow flow_solvent")
                .hasMessageContaining("compares creditDecision with \"approve\"")
                .hasMessageContaining("allowed: \"approved\", \"reject\"");
    }

    @Test
    void aRenamedOptionBreaksTheCompilationOfItsUsers() throws IOException {
        renameApprove();
        // Without the gateway check: what the compiler says about the code that uses the contract.
        final Path sources = tempDir.resolve("generated");
        SourceWriter.write(ContractSources.of(new FormReader().readAll(resourcesDir), PACKAGE), sources, PACKAGE);

        assertThat(compileWithUsage(sources)).contains("cannot find symbol").contains("APPROVE");
    }

    private void renameApprove() throws IOException {
        final Path form = resourcesDir.resolve(FORM_FILE);
        Files.writeString(form, Files.readString(form).replace("\"value\": \"approve\"", "\"value\": \"approved\""));
    }

    /** Compiles the generated sources and a class that uses them; returns the compiler output, empty on success. */
    private String compileWithUsage(final Path sources) throws IOException {
        final Path usage = tempDir.resolve("usage/CreditDecisionUsage.java");
        Files.createDirectories(usage.getParent());
        Files.writeString(usage, TestForms.resource("/rename/CreditDecisionUsage.java.txt"));
        final List<String> arguments = new ArrayList<>(List.of(
                "-d", tempDir.resolve("classes").toString(), "-classpath", classpath(), usage.toString()));
        try (Stream<Path> files = Files.walk(sources)) {
            files.filter(file -> file.toString().endsWith(".java")).forEach(file -> arguments.add(file.toString()));
        }
        final JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        final StringWriter output = new StringWriter();
        final boolean compiled = compiler.getTask(output, null, null, arguments.subList(0, 4), null,
                        compiler.getStandardFileManager(null, null, null)
                                .getJavaFileObjectsFromStrings(arguments.subList(4, arguments.size())))
                .call();
        return compiled ? "" : output.toString();
    }

    /** What the generated code needs: the runtime and the Jackson annotations. */
    private static String classpath() {
        return String.join(File.pathSeparator, location(FormDefinition.class), location(JsonValue.class));
    }

    private static String location(final Class<?> type) {
        try {
            return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
        } catch (final URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }
}
