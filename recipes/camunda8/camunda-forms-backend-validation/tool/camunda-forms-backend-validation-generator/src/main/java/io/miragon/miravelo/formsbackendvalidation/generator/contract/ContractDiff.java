package io.miragon.miravelo.formsbackendvalidation.generator.contract;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Compares the locked hashes with the hashes of the current forms. */
public final class ContractDiff {

    private ContractDiff() {}

    /** One line per form whose contract was removed, added or changed; empty when the lock matches. */
    public static List<String> between(final Map<String, String> locked, final Map<String, String> current) {
        final List<String> changes = new ArrayList<>();
        locked.forEach((formId, hash) -> {
            if (!current.containsKey(formId)) {
                changes.add(formId + ": form removed");
            } else if (!current.get(formId).equals(hash)) {
                changes.add(formId + ": contract changed");
            }
        });
        current.keySet().stream()
                .filter(formId -> !locked.containsKey(formId))
                .forEach(formId -> changes.add(formId + ": form added"));
        return changes;
    }
}
