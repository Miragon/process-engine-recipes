package io.miragon.miravelo.templates.openapi.spec;

import static io.miragon.miravelo.templates.openapi.TestSpecs.ARCHIVE_THING;
import static io.miragon.miravelo.templates.openapi.TestSpecs.GET_STATS;
import static io.miragon.miravelo.templates.openapi.TestSpecs.GET_THING;
import static io.miragon.miravelo.templates.openapi.TestSpecs.GET_TREE;
import static io.miragon.miravelo.templates.openapi.TestSpecs.LIST_THINGS;
import static io.miragon.miravelo.templates.openapi.TestSpecs.TOUCH_THING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.miragon.miravelo.templates.openapi.TemplateGenerationException;
import io.miragon.miravelo.templates.openapi.TestSpecs;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.media.Schema;
import java.util.LinkedHashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The response contract per operation of the mini spec, one test per form of the profile. */
class ResponseSchemasTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final OpenAPI MINI_SPEC = OpenApiSpecReader.read(TestSpecs.miniSpec(), "");

    private static final String THING = """
            {"type": "object", "properties": {"name": {"type": "string"}, "active": {"type": "boolean"}}}""";
    private static final String PROBLEM = """
            {"type": "object", "properties": {"detail": {"type": "string"}}}""";
    private static final String JOB = """
            {"type": "object", "properties": {"jobId": {"type": "string"}}}""";

    @Test
    void objectResponseBecomesItsFieldsAndNoErrorSchema() throws JsonProcessingException {
        final ResponseSchemas schemas = ResponseSchemas.of(MINI_SPEC, GET_THING);

        assertThat(schemas.success()).containsExactly(json(THING));
        assertThat(schemas.error()).isEmpty();
    }

    @Test
    void arrayResponseKeepsItsItemsAndEqualErrorSchemasAppearOnce() throws JsonProcessingException {
        final ResponseSchemas schemas = ResponseSchemas.of(MINI_SPEC, LIST_THINGS);

        assertThat(schemas.success()).containsExactly(json("{\"type\": \"array\", \"items\": " + THING + "}"));
        assertThat(schemas.error()).containsExactly(json(PROBLEM));
    }

    @Test
    void differentSuccessSchemasAreListedInStatusOrder() throws JsonProcessingException {
        final ResponseSchemas schemas = ResponseSchemas.of(MINI_SPEC, ARCHIVE_THING);

        assertThat(schemas.success()).containsExactly(json(THING), json(JOB));
        assertThat(schemas.error()).isEmpty();
    }

    @Test
    void operationWithoutDocumentedBodyHasEmptyLists() {
        final ResponseSchemas schemas = ResponseSchemas.of(MINI_SPEC, TOUCH_THING);

        assertThat(schemas.success()).isEmpty();
        assertThat(schemas.error()).isEmpty();
    }

    @Test
    void mapResponseBecomesAFreeObject() throws JsonProcessingException {
        final ResponseSchemas schemas = ResponseSchemas.of(MINI_SPEC, GET_STATS);

        assertThat(schemas.success()).containsExactly(json("{\"type\": \"object\"}"));
    }

    @Test
    void recursiveSchemaIsCutAsAFreeObject() throws JsonProcessingException {
        final ResponseSchemas schemas = ResponseSchemas.of(MINI_SPEC, GET_TREE);

        assertThat(schemas.success()).containsExactly(json("""
                        {"type": "object", "properties": {
                          "name": {"type": "string"},
                          "children": {"type": "array", "items": {"type": "object"}}}}"""));
    }

    @Test
    void nullableOpenApi31TypeKeepsItsType() throws JsonProcessingException {
        final Schema<?> nullableString = new Schema<>().types(new LinkedHashSet<>(List.of("string", "null")));
        final Schema<?> mixed = new Schema<>().types(new LinkedHashSet<>(List.of("string", "integer")));

        assertThat(SchemaProfile.of(nullableString)).isEqualTo(json("{\"type\": \"string\"}"));
        assertThat(SchemaProfile.of(mixed)).isEqualTo(json("{\"type\": \"object\"}"));
    }

    @Test
    void unknownOperationIsRejected() {
        assertThatThrownBy(() -> ResponseSchemas.of(MINI_SPEC, "doesNotExist"))
                .isInstanceOf(TemplateGenerationException.class)
                .hasMessageContaining("doesNotExist");
    }

    private static ObjectNode json(final String text) throws JsonProcessingException {
        return JSON.readValue(text, ObjectNode.class);
    }
}
