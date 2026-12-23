package io.miragon.miravelo.templates.openapi.config;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import io.miragon.miravelo.templates.openapi.TemplateGenerationException;
import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;

/**
 * Settings of the element template generation, loaded from the {@code element-templates.config.yaml} next to the spec of a vendor. Every
 * value is validated on construction; unknown YAML keys are rejected.
 *
 * <p>A value that starts with {@code =} is a FEEL expression and goes into the template as it is, for example the
 * secret reference {@code =camunda.secrets.BASE_URL} of Camunda 8.10. Any other value is a string literal.
 *
 * @param idPrefix prefix of template id and name: {@code <idPrefix><OperationId with upper-case first letter>}
 * @param baseUrl base of the request URL; overrides the servers of the spec, empty keeps them
 * @param authentication the hidden authentication of every template
 * @param retryBackoff value of the {@code retryBackoff} task header (ISO 8601 duration)
 * @param connectionTimeoutInSeconds default of the connection timeout property
 * @param readTimeoutInSeconds default of the read timeout property
 * @param defaultErrorExpression default of the editable {@code errorExpression} task header, a FEEL expression;
 *     empty leaves the header without default
 * @param operations the operation ids to generate a template for; an id the spec does not have fails the generation
 */
public record GeneratorConfig(
        String idPrefix,
        String baseUrl,
        Authentication authentication,
        String retryBackoff,
        int connectionTimeoutInSeconds,
        int readTimeoutInSeconds,
        String defaultErrorExpression,
        List<String> operations) {

    public static final String DEFAULT_RETRY_BACKOFF = "PT10S";
    public static final int DEFAULT_TIMEOUT_SECONDS = 20;

    public GeneratorConfig {
        Objects.requireNonNull(idPrefix, "idPrefix");
        Objects.requireNonNull(baseUrl, "baseUrl");
        Objects.requireNonNull(authentication, "authentication");
        Objects.requireNonNull(defaultErrorExpression, "defaultErrorExpression");
        Objects.requireNonNull(operations, "operations");
        requireDuration(retryBackoff);
        requireNotNegative("connectionTimeoutInSeconds", connectionTimeoutInSeconds);
        requireNotNegative("readTimeoutInSeconds", readTimeoutInSeconds);
        if (!defaultErrorExpression.isBlank() && !FeelValues.isExpression(defaultErrorExpression)) {
            throw new TemplateGenerationException(
                    "defaultErrorExpression must be a FEEL expression starting with '=': " + defaultErrorExpression);
        }
        if (operations.isEmpty()) {
            throw new TemplateGenerationException("Config declares no 'operations'");
        }
        operations = List.copyOf(operations);
    }

    /** YAML entry point: absent keys take their defaults, so that the record itself stays strict. */
    @JsonCreator
    public static GeneratorConfig fromYaml(
            @JsonProperty("idPrefix") final String idPrefix,
            @JsonProperty("baseUrl") final String baseUrl,
            @JsonProperty("authentication") final Authentication authentication,
            @JsonProperty("retryBackoff") final String retryBackoff,
            @JsonProperty("connectionTimeoutInSeconds") final Integer connectionTimeoutInSeconds,
            @JsonProperty("readTimeoutInSeconds") final Integer readTimeoutInSeconds,
            @JsonProperty("defaultErrorExpression") final String defaultErrorExpression,
            @JsonProperty("operations") final List<String> operations) {
        return new GeneratorConfig(
                Objects.requireNonNullElse(idPrefix, ""),
                Objects.requireNonNullElse(baseUrl, ""),
                Objects.requireNonNullElse(authentication, Authentication.NONE),
                Objects.requireNonNullElse(retryBackoff, DEFAULT_RETRY_BACKOFF),
                Objects.requireNonNullElse(connectionTimeoutInSeconds, DEFAULT_TIMEOUT_SECONDS),
                Objects.requireNonNullElse(readTimeoutInSeconds, DEFAULT_TIMEOUT_SECONDS),
                Objects.requireNonNullElse(defaultErrorExpression, ""),
                Objects.requireNonNullElse(operations, List.of()));
    }

    public static GeneratorConfig load(final File file) {
        final YAMLMapper yaml = YAMLMapper.builder()
                .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_ENUMS)
                .build();
        try {
            return yaml.readValue(file, GeneratorConfig.class);
        } catch (final IOException e) {
            throw new TemplateGenerationException("Invalid generator config " + file + ": " + e.getMessage(), e);
        }
    }

    private static void requireNotNegative(final String key, final int seconds) {
        if (seconds < 0) {
            throw new TemplateGenerationException(key + " must not be negative: " + seconds);
        }
    }

    private static void requireDuration(final String retryBackoff) {
        Objects.requireNonNull(retryBackoff, "retryBackoff");
        try {
            Duration.parse(retryBackoff);
        } catch (final DateTimeParseException e) {
            throw new TemplateGenerationException("retryBackoff is not an ISO 8601 duration: " + retryBackoff, e);
        }
    }

    public enum AuthenticationType {
        NONE,
        BASIC,
        BEARER
    }

    /**
     * The hidden authentication properties.
     *
     * @param type {@code NONE}, {@code BASIC} or {@code BEARER}
     * @param username basic auth only: value of the hidden {@code authentication.username} property, typically a
     *     secret reference such as {@code =camunda.secrets.USER}
     * @param password basic auth only: value of the hidden {@code authentication.password} property
     * @param token bearer auth only: value of the hidden {@code authentication.token} property, typically a secret
     *     reference
     */
    public record Authentication(AuthenticationType type, String username, String password, String token) {

        public static final Authentication NONE = new Authentication(AuthenticationType.NONE, "", "", "");

        public Authentication {
            Objects.requireNonNull(type, "authentication.type");
            Objects.requireNonNull(username, "authentication.username");
            Objects.requireNonNull(password, "authentication.password");
            Objects.requireNonNull(token, "authentication.token");
            if (type == AuthenticationType.BEARER && token.isBlank()) {
                throw new TemplateGenerationException("authentication.token is required for bearer authentication");
            }
        }

        @JsonCreator
        public static Authentication fromYaml(
                @JsonProperty("type") final AuthenticationType type,
                @JsonProperty("username") final String username,
                @JsonProperty("password") final String password,
                @JsonProperty("token") final String token) {
            return new Authentication(
                    Objects.requireNonNullElse(type, AuthenticationType.NONE),
                    Objects.requireNonNullElse(username, ""),
                    Objects.requireNonNullElse(password, ""),
                    Objects.requireNonNullElse(token, ""));
        }

        public static Authentication basic(final String username, final String password) {
            return new Authentication(AuthenticationType.BASIC, username, password, "");
        }

        public static Authentication bearer(final String token) {
            return new Authentication(AuthenticationType.BEARER, "", "", token);
        }
    }
}
