package io.miragon.miravelo.templates.openapi;

import static io.miragon.miravelo.templates.openapi.TestSpecs.CONNECTION_TIMEOUT_SECONDS;
import static io.miragon.miravelo.templates.openapi.TestSpecs.CREATE_THING;
import static io.miragon.miravelo.templates.openapi.TestSpecs.ERROR_EXPRESSION;
import static io.miragon.miravelo.templates.openapi.TestSpecs.GET_THING;
import static io.miragon.miravelo.templates.openapi.TestSpecs.ID_PREFIX;
import static io.miragon.miravelo.templates.openapi.TestSpecs.READ_TIMEOUT_SECONDS;
import static io.miragon.miravelo.templates.openapi.TestSpecs.miniConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import io.miragon.miravelo.templates.openapi.config.GeneratorConfig;
import io.miragon.miravelo.templates.openapi.template.ConnectorProperties;
import io.miragon.miravelo.templates.openapi.template.TemplateId;
import io.miragon.miravelo.templates.openapi.template.TemplateKeys;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Runs the generator against the mini spec and checks the templates it writes. */
class ElementTemplateGeneratorTest {

    private static final GeneratorConfig NO_AUTH_CONFIG = miniConfig(GeneratorConfig.Authentication.NONE);
    private static final String GET_THING_TEMPLATE_ID = "Mini-GetThing";
    private static final String VERBOSE_PARAMETER = "verbose";

    @TempDir
    Path outputDir;

    @Test
    void templateIdIsPrefixPlusCapitalizedOperationId() {
        assertThat(TemplateId.of(ID_PREFIX, GET_THING)).isEqualTo(GET_THING_TEMPLATE_ID);
    }

    @Test
    void templateIdAndNameFollowTheConfiguredPrefix() throws IOException {
        final GeneratedTemplate template = generate(NO_AUTH_CONFIG, GET_THING);

        assertThat(template.id()).isEqualTo(GET_THING_TEMPLATE_ID);
        assertThat(template.name()).isEqualTo(GET_THING_TEMPLATE_ID);
    }

    @Test
    void noAuthenticationBecomesHiddenNoAuthBinding() throws IOException {
        final GeneratedTemplate template = generate(NO_AUTH_CONFIG, GET_THING);

        assertThat(template.type(ConnectorProperties.AUTHENTICATION_TYPE)).isEqualTo(TemplateKeys.TYPE_HIDDEN);
        assertThat(template.value(ConnectorProperties.AUTHENTICATION_TYPE)).isEqualTo(ConnectorProperties.NO_AUTH);
        assertThat(template.hasProperty(ConnectorProperties.AUTHENTICATION_USERNAME))
                .isFalse();
    }

    @Test
    void basicAuthenticationBecomesHiddenCredentialBindings() throws IOException {
        final GeneratorConfig config =
                miniConfig(GeneratorConfig.Authentication.basic("{{secrets.USER}}", "{{secrets.PASSWORD}}"));

        final GeneratedTemplate template = generate(config, GET_THING);

        assertThat(template.value(ConnectorProperties.AUTHENTICATION_TYPE)).isEqualTo(ConnectorProperties.BASIC_AUTH);
        assertThat(template.value(ConnectorProperties.AUTHENTICATION_USERNAME)).isEqualTo("=\"{{secrets.USER}}\"");
        assertThat(template.value(ConnectorProperties.AUTHENTICATION_PASSWORD)).isEqualTo("=\"{{secrets.PASSWORD}}\"");
    }

    @Test
    void bearerAuthenticationBecomesHiddenTokenBinding() throws IOException {
        final GeneratorConfig config = miniConfig(GeneratorConfig.Authentication.bearer("{{secrets.TOKEN}}"));

        final GeneratedTemplate template = generate(config, GET_THING);

        assertThat(template.value(ConnectorProperties.AUTHENTICATION_TYPE)).isEqualTo(ConnectorProperties.BEARER_AUTH);
        assertThat(template.value(ConnectorProperties.AUTHENTICATION_TOKEN)).isEqualTo("=\"{{secrets.TOKEN}}\"");
        assertThat(template.type(ConnectorProperties.AUTHENTICATION_TOKEN)).isEqualTo(TemplateKeys.TYPE_HIDDEN);
    }

    @Test
    void aFeelSecretReferenceIsKeptAsExpression() throws IOException {
        final GeneratorConfig config =
                miniConfig(GeneratorConfig.Authentication.bearer("=camunda.secrets.TOKEN"));

        final GeneratedTemplate template = generate(config, GET_THING);

        assertThat(template.value(ConnectorProperties.AUTHENTICATION_TOKEN)).isEqualTo("=camunda.secrets.TOKEN");
    }

    @Test
    void operationIdIsHiddenWithTheConfiguredValue() throws IOException {
        final GeneratedTemplate template = generate(NO_AUTH_CONFIG, GET_THING);

        assertThat(template.type(ConnectorProperties.OPERATION_ID)).isEqualTo(TemplateKeys.TYPE_HIDDEN);
        assertThat(template.value(ConnectorProperties.OPERATION_ID)).isEqualTo(GET_THING);
    }

    @Test
    void theConfiguredBaseUrlGoesStraightIntoTheUrlExpression() throws IOException {
        final GeneratedTemplate template = generate(NO_AUTH_CONFIG, GET_THING);

        assertThat(template.hasProperty(ConnectorProperties.BASE_URL)).isFalse();
        assertThat(template.type(ConnectorProperties.URL)).isEqualTo(TemplateKeys.TYPE_HIDDEN);
        assertThat(template.value(ConnectorProperties.URL)).isEqualTo("= camunda.secrets.BASE_URL + operationPath");
    }

    @Test
    void aLiteralBaseUrlBecomesAFeelString() throws IOException {
        final GeneratorConfig config = new GeneratorConfig(
                ID_PREFIX, "https://things.example/v1", GeneratorConfig.Authentication.NONE, "PT1S", 1, 1, "",
                List.of(GET_THING));

        final GeneratedTemplate template = generate(config, GET_THING);

        assertThat(template.value(ConnectorProperties.URL))
                .isEqualTo("= \"https://things.example/v1\" + operationPath");
    }

    @Test
    void retryBackoffAndTimeoutsComeFromTheConfig() throws IOException {
        final GeneratedTemplate template = generate(NO_AUTH_CONFIG, GET_THING);

        assertThat(template.value(ConnectorProperties.RETRY_BACKOFF)).isEqualTo(NO_AUTH_CONFIG.retryBackoff());
        assertThat(template.intValue(ConnectorProperties.CONNECTION_TIMEOUT)).isEqualTo(CONNECTION_TIMEOUT_SECONDS);
        assertThat(template.intValue(ConnectorProperties.READ_TIMEOUT)).isEqualTo(READ_TIMEOUT_SECONDS);
    }

    @Test
    void theDefaultErrorExpressionIsAnEditableDefault() throws IOException {
        final GeneratedTemplate template = generate(NO_AUTH_CONFIG, GET_THING);

        assertThat(template.value(ConnectorProperties.ERROR_EXPRESSION)).isEqualTo(ERROR_EXPRESSION);
        assertThat(template.type(ConnectorProperties.ERROR_EXPRESSION)).isEqualTo("Text");
    }

    @Test
    void withoutDefaultTheErrorExpressionHasNoValue() throws IOException {
        final GeneratorConfig config = new GeneratorConfig(
                ID_PREFIX, "", GeneratorConfig.Authentication.NONE, "PT1S", 1, 1, "", List.of(GET_THING));

        final GeneratedTemplate template = generate(config, GET_THING);

        assertThat(template.hasValue(ConnectorProperties.ERROR_EXPRESSION)).isFalse();
    }

    @Test
    void anOperationIdTheSpecDoesNotHaveFailsTheGeneration() {
        final GeneratorConfig config = new GeneratorConfig(
                ID_PREFIX, "", GeneratorConfig.Authentication.NONE, "PT1S", 1, 1, "", List.of("getThingz"));

        assertThatThrownBy(() -> generate(config, "getThingz"))
                .isInstanceOf(TemplateGenerationException.class)
                .hasMessageContaining("getThingz");
    }

    @Test
    void pathParametersAreStringified() throws IOException {
        final GeneratedTemplate template = generate(NO_AUTH_CONFIG, GET_THING);

        assertThat(template.value(ConnectorProperties.OPERATION_PATH)).isEqualTo("=\"/things/\"+string(thingId)");
    }

    @Test
    void operationWithoutRequestBodyHasNoBodyBinding() throws IOException {
        final GeneratedTemplate template = generate(NO_AUTH_CONFIG, GET_THING);

        assertThat(template.hasProperty(ConnectorProperties.BODY)).isFalse();
    }

    @Test
    void optionalParametersAreOptionalAndBooleansAreFeelFields() throws IOException {
        final GeneratedTemplate template = generate(NO_AUTH_CONFIG, GET_THING);

        assertThat(template.optional("thingId")).isFalse();
        assertThat(template.optional(VERBOSE_PARAMETER)).isTrue();
        assertThat(template.type(VERBOSE_PARAMETER)).isEqualTo(TemplateKeys.TYPE_STRING);
        assertThat(template.feel(VERBOSE_PARAMETER)).isEqualTo(TemplateKeys.FEEL_REQUIRED);
    }

    @Test
    void requestBodyFieldsFollowTheSpecRequiredList() throws IOException {
        final GeneratedTemplate template = generate(NO_AUTH_CONFIG, CREATE_THING);

        assertThat(template.optional("name")).isFalse();
        assertThat(template.optional("active")).isTrue();
        assertThat(template.type(ConnectorProperties.BODY)).isEqualTo(TemplateKeys.TYPE_HIDDEN);
        assertThat(template.value(ConnectorProperties.BODY)).isEqualTo("={name:name,active:active}");
    }

    @Test
    void responseContractTravelsWithTheTemplate() throws IOException {
        final GeneratedTemplate template = generate(NO_AUTH_CONFIG, GET_THING);

        final JsonNode contract = template.responseSchema();
        assertThat(contract.get(TemplateKeys.RESPONSE_SUCCESS)).hasSize(1);
        assertThat(contract.at("/success/0/properties/name/type").asText()).isEqualTo("string");
        assertThat(contract.get(TemplateKeys.RESPONSE_ERROR)).isEmpty();
    }

    private GeneratedTemplate generate(final GeneratorConfig config, final String operationId) throws IOException {
        return GeneratedTemplate.generate(config, operationId, outputDir);
    }
}
