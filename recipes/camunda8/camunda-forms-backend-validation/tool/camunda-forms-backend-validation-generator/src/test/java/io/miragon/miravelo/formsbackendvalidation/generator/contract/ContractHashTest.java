package io.miragon.miravelo.formsbackendvalidation.generator.contract;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ContractHashTest {

    private static final String FORM_ID = "Form_CheckCreditRating";
    private static final String DECISION = "creditDecision";
    private static final String COMMENT = "rejectionReason";
    private static final String RADIO = "radio";
    private static final String TEXTAREA = "textarea";
    private static final List<String> OPTIONS = List.of("approve", "reject");

    @Test
    void sameContractHasTheSameHashWhateverTheFieldOrder() {
        final FormContract contract = new FormContract(FORM_ID, List.of(decision(OPTIONS), comment(false)));
        final FormContract reordered = new FormContract(FORM_ID, List.of(comment(false), decision(OPTIONS)));

        assertThat(ContractHash.of(contract)).startsWith("sha256:").isEqualTo(ContractHash.of(reordered));
    }

    @Test
    void renamedOptionChangesTheHash() {
        assertThat(ContractHash.of(form(decision(OPTIONS))))
                .isNotEqualTo(ContractHash.of(form(decision(List.of("approved", "reject")))));
    }

    @Test
    void requiredFlagChangesTheHash() {
        assertThat(ContractHash.of(form(comment(false)))).isNotEqualTo(ContractHash.of(form(comment(true))));
    }

    @Test
    void readOnlyFlagChangesTheHash() {
        assertThat(ContractHash.of(form(new FormContract.Field(COMMENT, TEXTAREA, false, true, List.of()))))
                .isNotEqualTo(ContractHash.of(form(comment(false))));
    }

    @Test
    void diffNamesChangedAddedAndRemovedForms() {
        final Map<String, String> locked = Map.of(FORM_ID, "sha256:a", "Form_Old", "sha256:b");
        final Map<String, String> current = Map.of(FORM_ID, "sha256:c", "Form_New", "sha256:d");

        assertThat(ContractDiff.between(locked, current))
                .containsExactlyInAnyOrder(
                        FORM_ID + ": contract changed", "Form_Old: form removed", "Form_New: form added");
        assertThat(ContractDiff.between(locked, locked)).isEmpty();
    }

    private static FormContract form(final FormContract.Field field) {
        return new FormContract(FORM_ID, List.of(field));
    }

    private static FormContract.Field decision(final List<String> options) {
        return new FormContract.Field(DECISION, RADIO, true, false, options);
    }

    private static FormContract.Field comment(final boolean required) {
        return new FormContract.Field(COMMENT, TEXTAREA, required, false, List.of());
    }
}
