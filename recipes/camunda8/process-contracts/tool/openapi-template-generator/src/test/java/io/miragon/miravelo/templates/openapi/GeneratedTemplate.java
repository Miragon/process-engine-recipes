package io.miragon.miravelo.templates.openapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.miragon.miravelo.templates.openapi.config.GeneratorConfig;
import io.miragon.miravelo.templates.openapi.template.TemplateId;
import io.miragon.miravelo.templates.openapi.template.TemplateKeys;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** A generated template read back from disk, with its properties indexed by input name or task header key. */
public final class GeneratedTemplate {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String HEADER_KEY = "key";

    private final JsonNode template;
    private final Map<String, JsonNode> properties = new LinkedHashMap<>();

    private GeneratedTemplate(final JsonNode template) {
        this.template = template;
        for (final JsonNode property : template.get(TemplateKeys.PROPERTIES)) {
            final JsonNode binding = property.get(TemplateKeys.BINDING);
            if (binding.has(TemplateKeys.NAME)) {
                properties.put(binding.get(TemplateKeys.NAME).asText(), property);
            } else if (binding.has(HEADER_KEY)) {
                properties.put(binding.get(HEADER_KEY).asText(), property);
            }
        }
    }

    /** Generates the templates of the config into the directory and reads the one of the operation back. */
    public static GeneratedTemplate generate(
            final GeneratorConfig config, final String operationId, final Path outputDir) throws IOException {
        new ElementTemplateGenerator().generate(TestSpecs.miniSpec(), config, outputDir);
        final String templateId = TemplateId.of(config.idPrefix(), operationId);
        return new GeneratedTemplate(
                JSON.readTree(outputDir.resolve(templateId + ".json").toFile()));
    }

    public String id() {
        return template.get(TemplateKeys.ID).asText();
    }

    public String name() {
        return template.get(TemplateKeys.NAME).asText();
    }

    /** The {@code x-response-schema} contract of the template. */
    public JsonNode responseSchema() {
        return template.get(TemplateKeys.RESPONSE_SCHEMA);
    }

    public boolean hasProperty(final String bindingName) {
        return properties.containsKey(bindingName);
    }

    public String type(final String bindingName) {
        return field(bindingName, TemplateKeys.TYPE).asText();
    }

    public String value(final String bindingName) {
        return field(bindingName, TemplateKeys.VALUE).asText();
    }

    public boolean hasValue(final String bindingName) {
        return field(bindingName, TemplateKeys.VALUE) != null;
    }

    public int intValue(final String bindingName) {
        return field(bindingName, TemplateKeys.VALUE).asInt();
    }

    public boolean optional(final String bindingName) {
        return field(bindingName, TemplateKeys.OPTIONAL).asBoolean();
    }

    public String feel(final String bindingName) {
        return field(bindingName, TemplateKeys.FEEL).asText();
    }

    private JsonNode field(final String bindingName, final String field) {
        final JsonNode property = properties.get(bindingName);
        if (property == null) {
            throw new AssertionError("Template has no property bound to " + bindingName + ": " + properties.keySet());
        }
        return property.get(field);
    }
}
