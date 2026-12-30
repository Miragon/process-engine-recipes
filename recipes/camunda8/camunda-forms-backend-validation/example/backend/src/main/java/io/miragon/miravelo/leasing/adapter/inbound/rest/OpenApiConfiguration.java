package io.miragon.miravelo.leasing.adapter.inbound.rest;

import io.miragon.miravelo.leasing.adapter.inbound.rest.model.ProblemDto;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The description of the API the frontend client is generated from. */
@Configuration
class OpenApiConfiguration {

    private static final String PROBLEM_SCHEMA = "#/components/schemas/Problem";

    @Bean
    OpenAPI openApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("MiraVelo leasing back office")
                        .version("1")
                        .description("User tasks by role, their forms and the submissions that complete them."));
    }

    /**
     * The shared error responses, typed as Problem: 400 for every request body, 401 for every operation, 404 for the
     * operations on one task. Then every property of every schema is required: the bodies are records, and a record
     * serializes every component (null included), so the generated client may rely on each property being present.
     * Whether it may be null says {@code @Nullable} on the record component.
     */
    @Bean
    OpenApiCustomizer problemsAndRequiredProperties() {
        return api -> {
            api.getComponents().getSchemas().putAll(ModelConverters.getInstance().readAll(ProblemDto.class));
            addProblemResponses(api);
            api.getComponents().getSchemas().values().stream()
                    .filter(schema -> schema.getProperties() != null)
                    .forEach(schema -> schema.setRequired(
                            schema.getProperties().keySet().stream().sorted().toList()));
        };
    }

    private static void addProblemResponses(final OpenAPI api) {
        api.getPaths().forEach((path, item) -> item.readOperations().forEach(operation -> {
            if (operation.getRequestBody() != null) {
                operation.getResponses().putIfAbsent("400", problem("The submission was rejected; violations names why"));
            }
            operation.getResponses().putIfAbsent("401", problem("Not signed in"));
            if (path.contains("{taskKey}")) {
                operation.getResponses().putIfAbsent("404", problem("No open task with this key for your roles"));
            }
        }));
    }

    private static ApiResponse problem(final String description) {
        return new ApiResponse()
                .description(description)
                .content(new Content()
                        .addMediaType(
                                ProblemDto.MEDIA_TYPE.toString(),
                                new MediaType().schema(new Schema<>().$ref(PROBLEM_SCHEMA))));
    }
}
