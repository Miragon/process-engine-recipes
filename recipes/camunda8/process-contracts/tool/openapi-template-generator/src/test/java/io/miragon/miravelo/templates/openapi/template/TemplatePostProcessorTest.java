package io.miragon.miravelo.templates.openapi.template;

import static io.miragon.miravelo.templates.openapi.TestSpecs.GET_THING;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.miragon.miravelo.templates.openapi.config.GeneratorConfig;
import io.miragon.miravelo.templates.openapi.json.JsonNodes;
import io.miragon.miravelo.templates.openapi.spec.ResponseSchemas;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Single steps of the chain on minimal templates; the end-to-end effect is covered by ElementTemplateGeneratorTest. */
class TemplatePostProcessorTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final int TIMEOUT_SECONDS = 3;
    private static final GeneratorConfig CONFIG = new GeneratorConfig(
            "Mini-",
            "",
            GeneratorConfig.Authentication.NONE,
            "PT1S",
            TIMEOUT_SECONDS,
            TIMEOUT_SECONDS + 1,
            "",
            List.of(GET_THING));
    private static final ResponseSchemas NO_RESPONSES = new ResponseSchemas(List.of(), List.of());

    @Test
    void emptyBaseUrlKeepsTheServersOfTheSpecEditable() {
        final ObjectNode template =
                template(visibleProperty(ConnectorProperties.BASE_URL, ConnectorProperties.GROUP_SERVER));

        process(template);

        assertThat(type(template, ConnectorProperties.BASE_URL)).isEqualTo(TemplateKeys.TYPE_STRING);
    }

    @Test
    void authenticationOfTheGeneratorIsReplacedInFrontOfTheServerGroup() {
        final ObjectNode template = template(
                visibleProperty(ConnectorProperties.AUTHENTICATION_TYPE, ConnectorProperties.GROUP_AUTHENTICATION),
                visibleProperty(ConnectorProperties.BASE_URL, ConnectorProperties.GROUP_SERVER));
        template.putArray(TemplateKeys.GROUPS)
                .addObject()
                .put(TemplateKeys.ID, ConnectorProperties.GROUP_AUTHENTICATION);

        process(template);

        assertThat(ids(template, TemplateKeys.PROPERTIES))
                .startsWith(ConnectorProperties.AUTHENTICATION_TYPE, ConnectorProperties.BASE_URL);
        assertThat(value(template, ConnectorProperties.AUTHENTICATION_TYPE)).isEqualTo(ConnectorProperties.NO_AUTH);
        assertThat(ids(template, TemplateKeys.GROUPS)).doesNotContain(ConnectorProperties.GROUP_AUTHENTICATION);
    }

    @Test
    void emptyBodyOfAnOperationWithoutRequestBodyIsDropped() {
        final ObjectNode body = visibleProperty(ConnectorProperties.BODY, ConnectorProperties.GROUP_REQUEST_BODY)
                .put(TemplateKeys.VALUE, ConnectorProperties.EMPTY_FEEL_EXPRESSION);
        final ObjectNode template = template(body);

        process(template);

        assertThat(ids(template, TemplateKeys.PROPERTIES)).doesNotContain(ConnectorProperties.BODY);
    }

    @Test
    void optionalFieldsLoseTheirNotEmptyConstraint() {
        final ObjectNode optional = visibleProperty("verbose", ConnectorProperties.GROUP_PARAMETERS);
        optional.putObject(TemplateKeys.CONSTRAINTS).put(TemplateKeys.NOT_EMPTY, true);
        final ObjectNode template = template(optional);

        new TemplatePostProcessor(CONFIG).process(template, GET_THING, Set.of("thingId"), NO_RESPONSES);

        final ObjectNode verbose = property(template, "verbose");
        assertThat(verbose.get(TemplateKeys.OPTIONAL).asBoolean()).isTrue();
        assertThat(verbose.has(TemplateKeys.CONSTRAINTS)).isFalse();
    }

    @Test
    void timeoutGroupAndPropertiesAreAppended() {
        final ObjectNode template = template();

        process(template);

        assertThat(ids(template, TemplateKeys.GROUPS)).contains(ConnectorProperties.GROUP_TIMEOUT);
        assertThat(intValue(template, ConnectorProperties.CONNECTION_TIMEOUT)).isEqualTo(TIMEOUT_SECONDS);
        assertThat(intValue(template, ConnectorProperties.READ_TIMEOUT)).isEqualTo(TIMEOUT_SECONDS + 1);
    }

    private static void process(final ObjectNode template) {
        new TemplatePostProcessor(CONFIG).process(template, GET_THING, Set.of(), NO_RESPONSES);
    }

    private static ObjectNode template(final ObjectNode... properties) {
        final ObjectNode template = JSON.createObjectNode();
        final ArrayNode array = template.putArray(TemplateKeys.PROPERTIES);
        for (final ObjectNode property : properties) {
            array.add(property);
        }
        return template;
    }

    /** A visible string input bound to a {@code zeebe:input} of the same name. */
    private static ObjectNode visibleProperty(final String id, final String group) {
        final ObjectNode property = JSON.createObjectNode();
        property.put(TemplateKeys.ID, id);
        property.put(TemplateKeys.GROUP, group);
        property.put(TemplateKeys.TYPE, TemplateKeys.TYPE_STRING);
        property.set(TemplateKeys.BINDING, TemplateProperties.inputBinding(id));
        return property;
    }

    private static ObjectNode property(final ObjectNode template, final String id) {
        return JsonNodes.findObject(
                        (ArrayNode) template.get(TemplateKeys.PROPERTIES),
                        p -> JsonNodes.hasText(p, TemplateKeys.ID, id))
                .orElseThrow(() -> new AssertionError("no property " + id));
    }

    private static List<String> ids(final ObjectNode template, final String array) {
        return template.get(array).findValues(TemplateKeys.ID).stream()
                .map(JsonNode::asText)
                .toList();
    }

    private static String type(final ObjectNode template, final String id) {
        return property(template, id).get(TemplateKeys.TYPE).asText();
    }

    private static String value(final ObjectNode template, final String id) {
        return property(template, id).get(TemplateKeys.VALUE).asText();
    }

    private static int intValue(final ObjectNode template, final String id) {
        return property(template, id).get(TemplateKeys.VALUE).asInt();
    }
}
