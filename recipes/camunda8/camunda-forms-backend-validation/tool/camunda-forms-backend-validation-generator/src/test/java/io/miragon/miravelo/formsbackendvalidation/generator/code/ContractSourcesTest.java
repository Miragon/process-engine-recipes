package io.miragon.miravelo.formsbackendvalidation.generator.code;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.miragon.miravelo.formsbackendvalidation.generator.FormContractException;
import io.miragon.miravelo.formsbackendvalidation.generator.TestForms;
import io.miragon.miravelo.formsbackendvalidation.generator.form.FormModel;
import io.miragon.miravelo.formsbackendvalidation.generator.form.FormReader;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Golden-file test: the sources generated from {@code Form_Sample.form} equal {@code src/test/resources/expected/}. */
class ContractSourcesTest {

    private static final String PACKAGE = "com.example.forms";
    private static final String TEST_FORM_ID = "Form_Test";

    @TempDir
    Path tempDir;

    @ParameterizedTest
    @ValueSource(strings = {"SampleForm", "SampleSubmission", "GeneratedForms"})
    void generatesTheExpectedSource(final String className) {
        final List<FormModel> forms = new FormReader().readAll(TestForms.fixtureDir());

        final GeneratedSource source = ContractSources.of(forms, PACKAGE).stream()
                .filter(generated -> generated.className().equals(className))
                .findFirst()
                .orElseThrow();

        assertThat(source.content()).isEqualTo(TestForms.resource("/expected/" + className + ".java.txt"));
    }

    @Test
    void rejectsKeysThatAreNoJavaNames() {
        final Path formsDir =
                TestForms.writeForm(tempDir, TEST_FORM_ID, "{\"type\": \"textfield\", \"key\": \"first-name\"}");
        final List<FormModel> forms = new FormReader().readAll(formsDir);

        assertThatThrownBy(() -> ContractSources.of(forms, PACKAGE))
                .isInstanceOf(FormContractException.class)
                .hasMessageContaining("first-name");
    }

    @Test
    void rejectsKeysThatAreJavaKeywords() {
        final Path formsDir =
                TestForms.writeForm(tempDir, TEST_FORM_ID, "{\"type\": \"textfield\", \"key\": \"default\"}");
        final List<FormModel> forms = new FormReader().readAll(formsDir);

        assertThatThrownBy(() -> ContractSources.of(forms, PACKAGE))
                .isInstanceOf(FormContractException.class)
                .hasMessageContaining("no Java keyword");
    }

    @Test
    void rejectsOptionsThatYieldTheSameJavaName() {
        final Path formsDir = TestForms.writeForm(
                tempDir,
                TEST_FORM_ID,
                "{\"type\": \"radio\", \"key\": \"state\", \"values\": [{\"value\": \"on-hold\"}, {\"value\": \"on hold\"}]}");
        final List<FormModel> forms = new FormReader().readAll(formsDir);

        assertThatThrownBy(() -> ContractSources.of(forms, PACKAGE))
                .isInstanceOf(FormContractException.class)
                .hasMessageContaining("ON_HOLD twice");
    }
}
