package io.miragon.miravelo.formsbackendvalidation.generator.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import io.miragon.miravelo.formsbackendvalidation.generator.TestForms;
import io.miragon.miravelo.formsbackendvalidation.generator.form.FormReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GatewayConditionsTest {

    private static final String FORM_ID = "Form_Review";
    private static final String DECISION = "{\"type\": \"radio\", \"key\": \"decision\","
            + " \"values\": [{\"value\": \"yes\"}, {\"value\": \"no\"}]}, {\"type\": \"textfield\", \"key\": \"note\"}";

    @TempDir
    Path tempDir;

    @Test
    void acceptsConditionsWithOfferedValues() throws IOException {
        final Path dir = modelWith("=decision = \"yes\"", FORM_ID);

        assertThat(violations(dir)).isEmpty();
    }

    @Test
    void reportsAValueTheFormDoesNotOffer() throws IOException {
        final Path dir = modelWith("=decision = \"maybe\"", FORM_ID);

        assertThat(violations(dir))
                .containsExactly("review.bpmn, flow flow_conditional: the condition compares decision with \"maybe\","
                        + " which is no option of Form_Review (allowed: \"yes\", \"no\")");
    }

    @Test
    void readsInequalitiesAndLiteralsOnTheLeft() throws IOException {
        assertThat(violations(modelWith("=decision != \"maybe\"", FORM_ID))).hasSize(1);
        assertThat(violations(modelWith("=\"maybe\" = decision", FORM_ID))).hasSize(1);
        assertThat(violations(modelWith("=decision = \"yes\" and other = \"maybe\"", FORM_ID))).isEmpty();
    }

    @Test
    void ignoresFieldsWithoutOptionsAndFormsTheProcessDoesNotLink() throws IOException {
        assertThat(violations(modelWith("=note = \"anything\"", FORM_ID))).isEmpty();
        assertThat(violations(modelWith("=decision = \"maybe\"", "Form_Other"))).isEmpty();
    }

    private Path modelWith(final String condition, final String linkedFormId) throws IOException {
        final Path dir = TestForms.writeForm(tempDir, FORM_ID, DECISION);
        Files.writeString(dir.resolve("review.bpmn"), """
                <?xml version="1.0" encoding="UTF-8"?>
                <bpmn:definitions xmlns:bpmn="http://www.omg.org/spec/BPMN/20100524/MODEL"
                    xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                    xmlns:zeebe="http://camunda.org/schema/zeebe/1.0" id="definitions_review">
                  <bpmn:process id="review" isExecutable="true">
                    <bpmn:userTask id="userTask_review">
                      <bpmn:extensionElements>
                        <zeebe:formDefinition formId="%s" />
                      </bpmn:extensionElements>
                    </bpmn:userTask>
                    <bpmn:sequenceFlow id="flow_conditional" sourceRef="gateway" targetRef="end">
                      <bpmn:conditionExpression xsi:type="bpmn:tFormalExpression">%s</bpmn:conditionExpression>
                    </bpmn:sequenceFlow>
                  </bpmn:process>
                </bpmn:definitions>
                """.formatted(linkedFormId, condition.replace("\"", "&quot;")));
        return dir;
    }

    private static java.util.List<String> violations(final Path dir) {
        return GatewayConditions.violations(dir, new FormReader().readAll(dir));
    }
}
