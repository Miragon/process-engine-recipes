package io.miragon.miravelo.formsbackendvalidation.runtime;

import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FieldKey;
import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FieldType;
import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormDefinition;
import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormField;
import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormId;
import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormSubmission;
import io.miragon.miravelo.formsbackendvalidation.runtime.contract.RegisteredForm;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.FormElement;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.FormHandler;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.SubmissionBinder;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A hand-written contract the way the generator writes one: a decision with two options and an optional comment. */
final class ReviewForm {

    static final FormId FORM_ID = new FormId("Form_Review");
    static final FieldKey DECISION = new FieldKey("decision");
    static final FieldKey COMMENT = new FieldKey("comment");

    static final FormDefinition DEFINITION = new FormDefinition(
            FORM_ID,
            "processes/review/Form_Review.form",
            List.of(
                    new FormField(DECISION, FieldType.RADIO, false, true, List.of(), "", List.of("yes", "no")),
                    new FormField(COMMENT, FieldType.TEXTAREA, false, false, List.of(), "", List.of())));

    static final RegisteredForm<Submission> CONTRACT = new RegisteredForm<>(DEFINITION, Submission.class);

    /** Binds without a JSON mapper: the test needs no Jackson. */
    static final SubmissionBinder BINDER = new SubmissionBinder() {
        @Override
        public <S> S bind(final Map<String, Object> values, final Class<S> type) {
            return type.cast(
                    new Submission((String) values.get(DECISION.value()), (String) values.get(COMMENT.value())));
        }
    };

    private ReviewForm() {}

    record Submission(String decision, String comment) implements FormSubmission {

        @Override
        public FormId formId() {
            return FORM_ID;
        }

        @Override
        public Map<String, Object> toVariables() {
            final Map<String, Object> variables = new LinkedHashMap<>();
            variables.put(DECISION.value(), decision);
            return variables;
        }
    }

    /** Remembers what it was handed and answers with the element it takes. */
    static final class RecordingHandler implements FormHandler<Submission, String, String> {

        private final FormElement element;
        private final RegisteredForm<Submission> contract;
        private Submission received;

        RecordingHandler(final FormElement element, final RegisteredForm<Submission> contract) {
            this.element = element;
            this.contract = contract;
        }

        @Override
        public FormElement element() {
            return element;
        }

        @Override
        public RegisteredForm<Submission> contract() {
            return contract;
        }

        @Override
        public String handle(final Submission submission, final String user) {
            received = submission;
            return element.elementId() + " by " + user;
        }

        Submission received() {
            return received;
        }
    }
}
