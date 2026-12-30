package io.miragon.miravelo.formsbackendvalidation.runtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormId;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.ElementId;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.FormDispatcher;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.FormElement;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.ProcessId;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.UnsupportedFormException;
import io.miragon.miravelo.formsbackendvalidation.runtime.validation.FieldError;
import io.miragon.miravelo.formsbackendvalidation.runtime.validation.FormSubmissionRejectedException;
import io.miragon.miravelo.formsbackendvalidation.runtime.validation.ViolationCode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FormDispatcherTest {

    private static final ProcessId PROCESS = new ProcessId("Process_Order");
    private static final FormElement FIRST_REVIEW = new FormElement(PROCESS, new ElementId("userTask_firstReview"));
    private static final FormElement SECOND_REVIEW = new FormElement(PROCESS, new ElementId("userTask_secondReview"));
    private static final String USER = "reviewer";

    private final ReviewForm.RecordingHandler first =
            new ReviewForm.RecordingHandler(FIRST_REVIEW, ReviewForm.CONTRACT);
    private final ReviewForm.RecordingHandler second =
            new ReviewForm.RecordingHandler(SECOND_REVIEW, ReviewForm.CONTRACT);
    private final FormDispatcher<String, String> dispatcher =
            new FormDispatcher<>(List.of(first, second), ReviewForm.BINDER);

    @Test
    void theElementSelectsTheHandlerAlsoWhenTwoElementsShareTheForm() {
        final String result = dispatcher.submit(
                SECOND_REVIEW, ReviewForm.FORM_ID, Map.of(ReviewForm.DECISION.value(), "yes"), Map.of(), USER);

        assertThat(result).isEqualTo("userTask_secondReview by reviewer");
        assertThat(second.received()).isEqualTo(new ReviewForm.Submission("yes", null));
        assertThat(first.received()).isNull();
    }

    @Test
    void valuesThatBreakTheContractNeverReachTheHandler() {
        assertThatThrownBy(() -> dispatcher.submit(
                        FIRST_REVIEW, ReviewForm.FORM_ID, Map.of(ReviewForm.DECISION.value(), "maybe"), Map.of(), USER))
                .isInstanceOfSatisfying(
                        FormSubmissionRejectedException.class,
                        rejected -> assertThat(rejected.errors())
                                .extracting(FieldError::field, FieldError::code)
                                .containsExactly(tuple(ReviewForm.DECISION, ViolationCode.INVALID_OPTION)));
        assertThat(first.received()).isNull();
    }

    @Test
    void anElementWithoutHandlerIsNotSupported() {
        final FormElement unknown = new FormElement(PROCESS, new ElementId("userTask_unknown"));

        assertThatThrownBy(() -> dispatcher.submit(unknown, ReviewForm.FORM_ID, Map.of(), Map.of(), USER))
                .isInstanceOf(UnsupportedFormException.class)
                .hasMessageContaining("userTask_unknown");
    }

    @Test
    void aDeployedFormOtherThanTheContractIsNotSupported() {
        assertThatThrownBy(() -> dispatcher.definition(FIRST_REVIEW, new FormId("Form_Other")))
                .isInstanceOf(UnsupportedFormException.class)
                .hasMessageContaining("Form_Other");
        assertThat(dispatcher.definition(FIRST_REVIEW, ReviewForm.FORM_ID)).isEqualTo(ReviewForm.DEFINITION);
    }

    @Test
    void twoHandlersForOneElementAreRefused() {
        final ReviewForm.RecordingHandler again = new ReviewForm.RecordingHandler(FIRST_REVIEW, ReviewForm.CONTRACT);

        assertThatThrownBy(() -> new FormDispatcher<>(List.of(first, again), ReviewForm.BINDER))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(FIRST_REVIEW.toString());
    }
}
