package io.miragon.miravelo.formsbackendvalidation.runtime.links;

import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.FormElement;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.FormHandler;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Compares the forms the models link with the handlers of an application: every linked form needs exactly one handler,
 * and that handler must expect the form the model links. A handler for an element no model links is a leftover.
 */
public final class FormHandlerCoverage {

    private FormHandlerCoverage() {}

    /** One line per element whose form has no handler, several handlers or a handler for another form; sorted. */
    public static List<String> violations(
            final Collection<FormLink> links, final Collection<? extends FormHandler<?, ?, ?>> handlers) {
        final Map<FormElement, List<FormHandler<?, ?, ?>>> byElement = new HashMap<>();
        for (final FormHandler<?, ?, ?> handler : handlers) {
            byElement.computeIfAbsent(handler.element(), element -> new ArrayList<>()).add(handler);
        }
        final List<String> violations = new ArrayList<>();
        for (final FormLink link : links) {
            final List<FormHandler<?, ?, ?>> found = byElement.remove(link.element());
            if (found == null) {
                violations.add(link.element() + ": no handler takes the form " + link.formId());
            } else if (found.size() > 1) {
                violations.add(link.element() + ": " + found.size() + " handlers take the form " + link.formId());
            } else if (!found.getFirst().contract().formId().equals(link.formId())) {
                violations.add(link.element() + ": the model links " + link.formId() + ", the handler expects "
                        + found.getFirst().contract().formId());
            }
        }
        byElement.keySet().forEach(element -> violations.add(element + ": a handler takes a form no model links"));
        return violations.stream().sorted().toList();
    }
}
