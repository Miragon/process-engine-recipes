package io.miragon.miravelo.formsbackendvalidation.generator.cli;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.miragon.miravelo.formsbackendvalidation.generator.FormContractException;
import io.miragon.miravelo.formsbackendvalidation.generator.TestForms;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FormsBackendValidationCliTest {

    private static final String FORM_ID = "Form_Review";
    private static final String TWO_OPTIONS = "{\"type\": \"radio\", \"key\": \"decision\", \"label\": \"Decide\","
            + " \"values\": [{\"value\": \"yes\"}, {\"value\": \"no\"}]}";
    private static final String TWO_OPTIONS_NEW_LABEL = TWO_OPTIONS.replace("Decide", "Your decision");
    private static final String ONE_OPTION =
            "{\"type\": \"radio\", \"key\": \"decision\", \"values\": [{\"value\": \"yes\"}]}";
    private static final String UPDATE = "update-lock";
    private static final String CHECK = "verify-lock";
    private static final String LOCK_FILE = "contracts.lock.json";

    @TempDir
    Path tempDir;

    @Test
    void lockHoldsOneHashPerForm() throws IOException {
        final Path lock = lockFor(TWO_OPTIONS);

        assertThat(Files.readString(lock))
                .contains("\"" + FORM_ID + "\" : \"sha256:")
                .doesNotContain("decision");
    }

    @Test
    void checkPassesWhenOnlyTheLabelChanged() {
        final Path lock = lockFor(TWO_OPTIONS);
        final Path formsDir = TestForms.writeForm(tempDir, FORM_ID, TWO_OPTIONS_NEW_LABEL);

        assertThatCode(() -> FormsBackendValidationCli.main(new String[] {CHECK, formsDir.toString(), lock.toString()}))
                .doesNotThrowAnyException();
    }

    @Test
    void checkNamesTheChangedFormAndTheUpdateCommand() {
        final Path lock = lockFor(TWO_OPTIONS);
        final Path formsDir = TestForms.writeForm(tempDir, FORM_ID, ONE_OPTION);

        assertThatThrownBy(() -> FormsBackendValidationCli.main(new String[] {CHECK, formsDir.toString(), lock.toString()}))
                .isInstanceOf(FormContractException.class)
                .hasMessageContaining(FORM_ID + ": contract changed")
                .hasMessageContaining(FormsBackendValidationCli.UPDATE_COMMAND);
    }

    @Test
    void updateWritesTheNewHash() throws IOException {
        final Path lock = lockFor(TWO_OPTIONS);
        final String locked = Files.readString(lock);
        final Path formsDir = TestForms.writeForm(tempDir, FORM_ID, ONE_OPTION);

        FormsBackendValidationCli.main(new String[] {UPDATE, formsDir.toString(), lock.toString()});

        assertThat(Files.readString(lock)).isNotEqualTo(locked);
        assertThatCode(() -> FormsBackendValidationCli.main(new String[] {CHECK, formsDir.toString(), lock.toString()}))
                .doesNotThrowAnyException();
    }

    @Test
    void generateWritesOneFilePerClass() {
        final Path formsDir = TestForms.writeForm(tempDir, FORM_ID, TWO_OPTIONS);
        final Path sourceRoot = tempDir.resolve("generated");

        FormsBackendValidationCli.main(new String[] {"generate", formsDir.toString(), sourceRoot.toString(), "com.example"});

        assertThat(sourceRoot.resolve("com/example"))
                .isDirectoryContaining("glob:**/ReviewForm.java")
                .isDirectoryContaining("glob:**/ReviewSubmission.java")
                .isDirectoryContaining("glob:**/GeneratedForms.java");
    }

    @Test
    void lockWithoutFormsIsRejected() throws IOException {
        final Path formsDir = TestForms.writeForm(tempDir, FORM_ID, TWO_OPTIONS);
        final Path lock = Files.writeString(tempDir.resolve(LOCK_FILE), "{}");

        assertThatThrownBy(() -> FormsBackendValidationCli.main(new String[] {CHECK, formsDir.toString(), lock.toString()}))
                .isInstanceOf(FormContractException.class)
                .hasMessageContaining("no forms");
    }

    @Test
    void rejectsUnknownCommandsAndWrongArguments() {
        assertThatThrownBy(() -> FormsBackendValidationCli.main(new String[] {"lint", "a", "b"}))
                .isInstanceOf(FormContractException.class)
                .hasMessageContaining("Usage");
        assertThatThrownBy(() -> FormsBackendValidationCli.main(new String[] {CHECK, "a"}))
                .isInstanceOf(FormContractException.class)
                .hasMessageContaining("Usage");
    }

    private Path lockFor(final String components) {
        final Path formsDir = TestForms.writeForm(tempDir.resolve("locked"), FORM_ID, components);
        final Path lock = tempDir.resolve(LOCK_FILE);
        FormsBackendValidationCli.main(new String[] {UPDATE, formsDir.toString(), lock.toString()});
        return lock;
    }
}
