package io.miragon.miravelo.leasing.adapter.inbound.rest.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

/**
 * Every error of the API as {@code application/problem+json} (RFC 9457), with one extension: {@code violations}, the
 * rejected values of a form submission. The UI shows {@code detail} and one line per violation.
 */
@Schema(name = "Problem")
public record ProblemDto(String type, String title, int status, String detail, List<Violation> violations) {

    public static final MediaType MEDIA_TYPE = MediaType.APPLICATION_PROBLEM_JSON;

    public ProblemDto {
        violations = List.copyOf(violations);
    }

    public static ProblemDto of(final HttpStatus status, final String detail, final List<Violation> violations) {
        return new ProblemDto("about:blank", status.getReasonPhrase(), status.value(), detail, violations);
    }

    /**
     * A rejected value.
     *
     * @param field the key of the form field
     * @param code what is wrong: required, minLength, maxLength, min, max, pattern, invalidOption, invalidType, hidden,
     *     unknown
     * @param params what a message needs, e.g. {@code {"value": 60}} for maxLength
     */
    @Schema(name = "Violation")
    public record Violation(
            String field,
            String code,
            @Schema(type = "object", additionalProperties = Schema.AdditionalPropertiesValue.TRUE)
                    Map<String, Object> params) {}
}
