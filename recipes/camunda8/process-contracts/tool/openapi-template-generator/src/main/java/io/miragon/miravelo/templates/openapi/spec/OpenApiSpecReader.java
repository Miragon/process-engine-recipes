package io.miragon.miravelo.templates.openapi.spec;

import io.miragon.miravelo.templates.openapi.TemplateGenerationException;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.parser.OpenAPIV3Parser;
import io.swagger.v3.parser.core.models.ParseOptions;
import java.io.File;
import java.util.List;

/** Reads a spec (Swagger 2.0 is converted to OpenAPI 3), applies the configured base URL and drops security. */
public final class OpenApiSpecReader {

    private OpenApiSpecReader() {}

    public static OpenAPI read(final File specFile, final String baseUrl) {
        final ParseOptions options = new ParseOptions();
        options.setResolve(true);
        options.setResolveFully(true);
        final OpenAPI openApi = new OpenAPIV3Parser().read(specFile.getAbsolutePath(), null, options);
        if (openApi == null) {
            throw new TemplateGenerationException("OpenAPI spec could not be parsed: " + specFile);
        }
        if (!baseUrl.isBlank()) {
            openApi.setServers(List.of(new Server().url(baseUrl.replaceAll("/+$", ""))));
        }
        dropSecurityRequirements(openApi);
        return openApi;
    }

    /**
     * Authentication is configured in the generator config, not taken from the spec: the official generator rejects
     * operations whose security scheme it cannot map (for example OAuth2 implicit flows).
     */
    private static void dropSecurityRequirements(final OpenAPI openApi) {
        openApi.setSecurity(null);
        if (openApi.getComponents() != null) {
            openApi.getComponents().setSecuritySchemes(null);
        }
        if (openApi.getPaths() == null) {
            return;
        }
        for (final PathItem path : openApi.getPaths().values()) {
            for (final Operation operation : path.readOperations()) {
                operation.setSecurity(null);
            }
        }
    }
}
