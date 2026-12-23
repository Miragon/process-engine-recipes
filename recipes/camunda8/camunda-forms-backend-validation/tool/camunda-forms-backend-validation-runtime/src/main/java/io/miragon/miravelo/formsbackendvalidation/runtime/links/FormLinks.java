package io.miragon.miravelo.formsbackendvalidation.runtime.links;

import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormId;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.ElementId;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.FormElement;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.ProcessId;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

/**
 * Reads the forms a BPMN model links by id: every start event and user task with a {@code zeebe:formDefinition} that
 * names a {@code formId}. Forms embedded with a {@code formKey} have no contract and are left out.
 */
public final class FormLinks {

    private static final String BPMN = "http://www.omg.org/spec/BPMN/20100524/MODEL";
    private static final String ZEEBE = "http://camunda.org/schema/zeebe/1.0";
    private static final Set<String> ELEMENTS_WITH_FORMS = Set.of("startEvent", "userTask");

    private FormLinks() {}

    /** The links of every process in the model, in the order of the model. */
    public static List<FormLink> read(final InputStream model) throws IOException {
        final Document document = parse(model);
        final List<FormLink> links = new ArrayList<>();
        final NodeList processes = document.getElementsByTagNameNS(BPMN, "process");
        for (int i = 0; i < processes.getLength(); i++) {
            final Element process = (Element) processes.item(i);
            final ProcessId processId = new ProcessId(process.getAttribute("id"));
            final NodeList elements = process.getElementsByTagNameNS(BPMN, "*");
            for (int j = 0; j < elements.getLength(); j++) {
                final Element element = (Element) elements.item(j);
                if (ELEMENTS_WITH_FORMS.contains(element.getLocalName())) {
                    formId(element).ifPresent(formId -> links.add(new FormLink(
                            new FormElement(processId, new ElementId(element.getAttribute("id"))), formId)));
                }
            }
        }
        return links;
    }

    /** The {@code formId} of the element's own {@code zeebe:formDefinition}, not one of a nested element. */
    private static Optional<FormId> formId(final Element element) {
        for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element extension
                    && BPMN.equals(extension.getNamespaceURI())
                    && "extensionElements".equals(extension.getLocalName())) {
                final NodeList definitions = extension.getElementsByTagNameNS(ZEEBE, "formDefinition");
                for (int i = 0; i < definitions.getLength(); i++) {
                    final String formId = ((Element) definitions.item(i)).getAttribute("formId");
                    if (!formId.isBlank()) {
                        return Optional.of(new FormId(formId));
                    }
                }
            }
        }
        return Optional.empty();
    }

    private static Document parse(final InputStream model) throws IOException {
        try {
            final DocumentBuilderFactory factory = DocumentBuilderFactory.newDefaultNSInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setExpandEntityReferences(false);
            return factory.newDocumentBuilder().parse(model);
        } catch (final ParserConfigurationException | SAXException e) {
            throw new IOException("Not a readable BPMN model", e);
        }
    }
}
