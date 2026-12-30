package io.miragon.miravelo.leasing.adapter.outbound.forms;

import io.miragon.miravelo.formsbackendvalidation.runtime.contract.FormId;
import io.miragon.miravelo.leasing.application.port.outbound.FormSchemaPort;
import io.miragon.miravelo.leasing.forms.GeneratedForms;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.NoSuchElementException;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * The schema of a form from the classpath, the same file the backend deploys and the contract was generated from. Only
 * forms with a generated contract are served.
 */
@Component
class ClasspathFormSchemas implements FormSchemaPort {

    private static final TypeReference<Map<String, Object>> JSON_OBJECT = new TypeReference<>() {};

    private final JsonMapper json;

    ClasspathFormSchemas(final JsonMapper json) {
        this.json = json;
    }

    @Override
    public Map<String, Object> schema(final FormId formId) {
        final String resource = GeneratedForms.byFormId(formId)
                .orElseThrow(() -> new NoSuchElementException("No contract for the form " + formId))
                .definition()
                .resource();
        try (InputStream schema = new ClassPathResource(resource).getInputStream()) {
            return json.readValue(schema, JSON_OBJECT);
        } catch (final IOException e) {
            throw new UncheckedIOException("Cannot read the form " + resource, e);
        }
    }
}
