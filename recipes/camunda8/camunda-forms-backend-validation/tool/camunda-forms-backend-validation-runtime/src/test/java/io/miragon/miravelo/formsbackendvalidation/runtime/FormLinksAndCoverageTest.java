package io.miragon.miravelo.formsbackendvalidation.runtime;

import static org.assertj.core.api.Assertions.assertThat;

import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormId;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.ElementId;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.ProcessId;
import io.miragon.miravelo.formsbackendvalidation.runtime.links.FormHandlerCoverage;
import io.miragon.miravelo.formsbackendvalidation.runtime.links.FormLink;
import io.miragon.miravelo.formsbackendvalidation.runtime.links.FormLinks;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.FormElement;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class FormLinksAndCoverageTest {

    private static final String MODEL = """
            <bpmn:definitions xmlns:bpmn="http://www.omg.org/spec/BPMN/20100524/MODEL"
                xmlns:zeebe="http://camunda.org/schema/zeebe/1.0" id="Definitions_1">
              <bpmn:process id="Process_Order" isExecutable="true">
                <bpmn:startEvent id="startEvent_ordered">
                  <bpmn:extensionElements><zeebe:formDefinition formId="Form_Order" /></bpmn:extensionElements>
                </bpmn:startEvent>
                <bpmn:userTask id="userTask_review">
                  <bpmn:extensionElements>
                    <zeebe:userTask />
                    <zeebe:formDefinition formId="Form_Review" />
                  </bpmn:extensionElements>
                </bpmn:userTask>
                <bpmn:userTask id="userTask_legacy">
                  <bpmn:extensionElements><zeebe:formDefinition formKey="camunda-forms:bpmn:x" /></bpmn:extensionElements>
                </bpmn:userTask>
              </bpmn:process>
            </bpmn:definitions>
            """;

    private static final ProcessId PROCESS = new ProcessId("Process_Order");
    private static final FormElement ORDERED = new FormElement(PROCESS, new ElementId("startEvent_ordered"));
    private static final FormElement REVIEW = new FormElement(PROCESS, new ElementId("userTask_review"));

    @Test
    void readsEveryElementWithAFormById() throws IOException {
        assertThat(links())
                .containsExactly(
                        new FormLink(ORDERED, new FormId("Form_Order")), new FormLink(REVIEW, ReviewForm.FORM_ID));
    }

    @Test
    void everyLinkedFormNeedsExactlyOneHandlerWithItsContract() throws IOException {
        final List<FormLink> links = links();
        final ReviewForm.RecordingHandler review = new ReviewForm.RecordingHandler(REVIEW, ReviewForm.CONTRACT);
        final ReviewForm.RecordingHandler wrongForm = new ReviewForm.RecordingHandler(ORDERED, ReviewForm.CONTRACT);
        final ReviewForm.RecordingHandler leftOver = new ReviewForm.RecordingHandler(
                new FormElement(PROCESS, new ElementId("userTask_removed")), ReviewForm.CONTRACT);

        assertThat(FormHandlerCoverage.violations(links, List.of(review)))
                .containsExactly("Process_Order/startEvent_ordered: no handler takes the form Form_Order");
        assertThat(FormHandlerCoverage.violations(links, List.of(review, review, wrongForm, leftOver)))
                .containsExactly(
                        "Process_Order/startEvent_ordered: the model links Form_Order, the handler expects Form_Review",
                        "Process_Order/userTask_removed: a handler takes a form no model links",
                        "Process_Order/userTask_review: 2 handlers take the form Form_Review");
    }

    private static List<FormLink> links() throws IOException {
        return FormLinks.read(new ByteArrayInputStream(MODEL.getBytes(StandardCharsets.UTF_8)));
    }
}
