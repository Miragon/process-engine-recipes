package io.miragon.miravelo.templates.openapi;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.miragon.miravelo.templates.openapi.config.GeneratorConfig;
import io.miragon.miravelo.templates.openapi.spec.OpenApiSpecReader;
import io.miragon.miravelo.templates.openapi.spec.Operations;
import io.miragon.miravelo.templates.openapi.spec.RequiredFields;
import io.miragon.miravelo.templates.openapi.spec.ResponseSchemas;
import io.miragon.miravelo.templates.openapi.template.TemplateId;
import io.miragon.miravelo.templates.openapi.template.TemplatePostProcessor;
import io.miragon.miravelo.templates.openapi.template.TemplateWriter;
import io.camunda.connector.generator.api.GeneratorConfiguration;
import io.camunda.connector.generator.dsl.ElementTemplate;
import io.camunda.connector.generator.openapi.OpenApiGenerationSource;
import io.camunda.connector.generator.openapi.OpenApiGenerationSource.Options;
import io.camunda.connector.generator.openapi.OpenApiOutboundTemplateGenerator;
import io.swagger.v3.oas.models.OpenAPI;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Generates one Camunda 8 element template per operation with the official generator from
 * {@code io.camunda.connector:openapi-parser}, then applies the {@link TemplatePostProcessor} chain that turns the
 * generic proposal into a single-operation template of the recipe.
 */
public final class ElementTemplateGenerator {

    private static final Logger LOG = LoggerFactory.getLogger(ElementTemplateGenerator.class);

    private final ObjectMapper mapper = new ObjectMapper();
    private final OpenApiOutboundTemplateGenerator generator = new OpenApiOutboundTemplateGenerator();
    private final TemplateWriter writer = new TemplateWriter();

    /** Writes one template per configured operation into the output directory and returns the files. */
    public List<Path> generate(final File specFile, final GeneratorConfig config, final Path outputDir) {
        final OpenAPI openApi = OpenApiSpecReader.read(specFile, config.baseUrl());
        final TemplatePostProcessor postProcessor = new TemplatePostProcessor(config);

        final List<Path> generated = new ArrayList<>();
        for (final String operationId : config.operations()) {
            if (Operations.find(openApi, operationId).isEmpty()) {
                throw new TemplateGenerationException(
                        "Operation " + operationId + " of the config is not in " + specFile.getName());
            }
            final Set<String> requiredFields = RequiredFields.of(openApi, operationId);
            final ResponseSchemas responseSchemas = ResponseSchemas.of(openApi, operationId);
            for (final ElementTemplate template : generateTemplates(openApi, operationId)) {
                final ObjectNode node = mapper.valueToTree(template);
                postProcessor.process(node, operationId, requiredFields, responseSchemas);
                final Path file = writer.write(node, TemplateId.of(config.idPrefix(), operationId), outputDir);
                LOG.info("Generated {} version {}", file.getFileName(), node.path("version").asInt());
                generated.add(file);
            }
        }
        LOG.info("{} element template(s) generated from {}", generated.size(), specFile.getName());
        return generated;
    }

    private List<ElementTemplate> generateTemplates(final OpenAPI openApi, final String operationId) {
        final OpenApiGenerationSource source =
                new OpenApiGenerationSource(openApi, Set.of(operationId), new Options(false));
        final List<ElementTemplate> templates = generator.generate(source, GeneratorConfiguration.DEFAULT);
        if (templates.isEmpty()) {
            throw new TemplateGenerationException("No template generated for operation " + operationId);
        }
        return templates;
    }
}
