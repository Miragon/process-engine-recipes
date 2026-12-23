package io.miragon.miravelo.formsbackendvalidation.generator.gateway;

import io.miragon.miravelo.formsbackendvalidation.generator.FormContractException;
import io.miragon.miravelo.formsbackendvalidation.generator.form.FormField;
import io.miragon.miravelo.formsbackendvalidation.generator.form.FormModel;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

/**
 * Checks the conditions of the sequence flows against the forms their process links: a condition that compares an
 * option field with a string literal ({@code =creditDecision = "approve"}) must use a value the form offers. Without
 * this check a renamed option keeps every model valid while every instance takes the default flow.
 */
public final class GatewayConditions {

    private static final String BPMN = "http://www.omg.org/spec/BPMN/20100524/MODEL";
    private static final String ZEEBE = "http://camunda.org/schema/zeebe/1.0";
    private static final String BPMN_EXTENSION = ".bpmn";

    /** {@code key = "value"}, {@code key != "value"} and the same with the literal first. */
    private static final Pattern KEY_FIRST =
            Pattern.compile("(?<![\\w.])([A-Za-z_][A-Za-z0-9_]*)\\s*(?:!=|=)\\s*\"([^\"]*)\"");

    private static final Pattern LITERAL_FIRST =
            Pattern.compile("\"([^\"]*)\"\\s*(?:!=|=)\\s*([A-Za-z_][A-Za-z0-9_]*)(?![\\w.])");

    private GatewayConditions() {}

    /** One line per condition that compares an option field with a value its form does not offer; sorted. */
    public static List<String> violations(final Path resourcesDir, final List<FormModel> forms) {
        final Map<String, FormModel> formsById = new HashMap<>();
        forms.forEach(form -> formsById.put(form.formId(), form));
        final List<String> violations = new ArrayList<>();
        for (final Path model : models(resourcesDir)) {
            final Document document = parse(model);
            final NodeList processes = document.getElementsByTagNameNS(BPMN, "process");
            for (int i = 0; i < processes.getLength(); i++) {
                violations.addAll(violations(
                        resourcesDir.relativize(model).toString(), (Element) processes.item(i), formsById));
            }
        }
        return violations.stream().sorted().toList();
    }

    private static List<String> violations(
            final String model, final Element process, final Map<String, FormModel> formsById) {
        final List<FormModel> linked = linkedForms(process, formsById);
        final List<String> violations = new ArrayList<>();
        final NodeList flows = process.getElementsByTagNameNS(BPMN, "sequenceFlow");
        for (int i = 0; i < flows.getLength(); i++) {
            final Element flow = (Element) flows.item(i);
            final NodeList conditions = flow.getElementsByTagNameNS(BPMN, "conditionExpression");
            if (conditions.getLength() == 0) {
                continue;
            }
            final String condition = conditions.item(0).getTextContent();
            for (final Comparison comparison : comparisons(condition)) {
                for (final FormModel form : linked) {
                    option(form, comparison.key())
                            .filter(field -> !field.options().contains(comparison.value()))
                            .ifPresent(field -> violations.add(model + ", flow " + flow.getAttribute("id")
                                    + ": the condition compares " + comparison.key() + " with \"" + comparison.value()
                                    + "\", which is no option of " + form.formId() + " (allowed: "
                                    + field.options().stream()
                                            .map(value -> "\"" + value + "\"")
                                            .collect(Collectors.joining(", "))
                                    + ")"));
                }
            }
        }
        return violations;
    }

    /** The forms the start events and user tasks of the process link by id. */
    private static List<FormModel> linkedForms(final Element process, final Map<String, FormModel> formsById) {
        final List<FormModel> linked = new ArrayList<>();
        final NodeList definitions = process.getElementsByTagNameNS(ZEEBE, "formDefinition");
        for (int i = 0; i < definitions.getLength(); i++) {
            final FormModel form = formsById.get(((Element) definitions.item(i)).getAttribute("formId"));
            if (form != null && !linked.contains(form)) {
                linked.add(form);
            }
        }
        return linked;
    }

    private static Optional<FormField> option(final FormModel form, final String key) {
        return form.fields().stream()
                .filter(field -> field.key().equals(key) && field.hasOptions())
                .findFirst();
    }

    static List<Comparison> comparisons(final String condition) {
        final List<Comparison> comparisons = new ArrayList<>();
        final Matcher keyFirst = KEY_FIRST.matcher(condition);
        while (keyFirst.find()) {
            comparisons.add(new Comparison(keyFirst.group(1), keyFirst.group(2)));
        }
        final Matcher literalFirst = LITERAL_FIRST.matcher(condition);
        while (literalFirst.find()) {
            comparisons.add(new Comparison(literalFirst.group(2), literalFirst.group(1)));
        }
        return comparisons;
    }

    private static List<Path> models(final Path resourcesDir) {
        try (Stream<Path> files = Files.walk(resourcesDir)) {
            return files.filter(Files::isRegularFile)
                    .filter(file -> file.getFileName().toString().endsWith(BPMN_EXTENSION))
                    .sorted()
                    .toList();
        } catch (final IOException e) {
            throw new FormContractException("Cannot list the models below " + resourcesDir, e);
        }
    }

    private static Document parse(final Path model) {
        try {
            final DocumentBuilderFactory factory = DocumentBuilderFactory.newDefaultNSInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setExpandEntityReferences(false);
            return factory.newDocumentBuilder().parse(model.toFile());
        } catch (final IOException | ParserConfigurationException | SAXException e) {
            throw new FormContractException("Not a readable BPMN model: " + model, e);
        }
    }

    record Comparison(String key, String value) {}
}
