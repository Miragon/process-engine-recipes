package io.miragon.miravelo.leasing;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;

import com.atlassian.oai.validator.OpenApiInteractionValidator;
import com.atlassian.oai.validator.model.Request;
import com.atlassian.oai.validator.model.SimpleRequest;
import com.atlassian.oai.validator.model.SimpleResponse;
import com.atlassian.oai.validator.report.ValidationReport;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.http.HttpHeader;
import com.github.tomakehurst.wiremock.http.LoggedResponse;
import com.github.tomakehurst.wiremock.stubbing.ServeEvent;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.context.support.TestPropertySourceUtils;
import org.testcontainers.Testcontainers;

/**
 * The credit check service in the tests: a WireMock server on the host that plays its API, and its OpenAPI spec
 * {@code credit-check-service/openapi.yaml}, the same file the REST templates are generated from.
 *
 * <p>The REST tasks run in the connectors container that Camunda Process Test starts next to Camunda. As an
 * initializer this class makes the stub reachable from the containers ({@code host.testcontainers.internal}) and
 * points the cluster secrets of the templates at it, before the runtime starts: Camunda Process Test fixes the
 * secrets when it starts the containers.
 *
 * <p>The stubs match on method and path only, so a request with a wrong body or a missing token still gets an
 * answer, and {@link #specViolations()} names it: every recorded request and every stubbed response is validated
 * against the spec. A stub that answers with a field the spec does not document fails the same way.
 */
final class CreditCheckService implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    static final String TOKEN = "test-token";

    private static final String SPEC = Path.of("..", "credit-check-service", "openapi.yaml")
            .toAbsolutePath()
            .normalize()
            .toUri()
            .toString();
    private static final String HOST_FROM_CONTAINERS = "host.testcontainers.internal";
    private static final String SECRETS = "camunda.process-test.cluster-secrets.";

    private static final WireMockServer SERVER = startedServer();
    private static final OpenApiInteractionValidator VALIDATOR = OpenApiInteractionValidator
            .createForSpecificationUrl(SPEC)
            // The base URL secret points at the WireMock root, not at the server path of the spec.
            .withBasePathOverride("/")
            .build();

    @Override
    public void initialize(final ConfigurableApplicationContext context) {
        Testcontainers.exposeHostPorts(SERVER.port());
        TestPropertySourceUtils.addInlinedPropertiesToEnvironment(
                context,
                SECRETS + "CREDIT_CHECK_BASE_URL=http://" + HOST_FROM_CONTAINERS + ":" + SERVER.port(),
                SECRETS + "CREDIT_CHECK_TOKEN=" + TOKEN);
    }

    static void stub(final MappingBuilder mapping) {
        SERVER.stubFor(mapping);
    }

    static List<LoggedRequest> requests() {
        return SERVER.getAllServeEvents().stream().map(ServeEvent::getRequest).toList();
    }

    static void reset() {
        SERVER.resetAll();
    }

    /** Every request and response that does not match the spec, one line each; empty when all match. */
    static List<String> specViolations() {
        final List<String> violations = new ArrayList<>();
        for (final ServeEvent event : SERVER.getAllServeEvents()) {
            final LoggedRequest request = event.getRequest();
            final ValidationReport report = VALIDATOR.validate(toRequest(request), toResponse(event.getResponse()));
            report.getMessages().forEach(message -> violations.add(
                    "credit-check-service " + request.getMethod() + " " + request.getUrl() + ": "
                            + message.getMessage()));
        }
        return violations;
    }

    private static WireMockServer startedServer() {
        final WireMockServer server = new WireMockServer(wireMockConfig().dynamicPort());
        server.start();
        return server;
    }

    private static Request toRequest(final LoggedRequest request) {
        final SimpleRequest.Builder builder =
                new SimpleRequest.Builder(request.getMethod().getName(), request.getUrl());
        for (final HttpHeader header : request.getHeaders().all()) {
            builder.withHeader(header.key(), header.values());
        }
        final String body = request.getBodyAsString();
        if (body != null && !body.isEmpty()) {
            builder.withBody(body);
        }
        return builder.build();
    }

    private static SimpleResponse toResponse(final LoggedResponse response) {
        final SimpleResponse.Builder builder = SimpleResponse.Builder.status(response.getStatus());
        if (response.getHeaders() != null) {
            for (final HttpHeader header : response.getHeaders().all()) {
                builder.withHeader(header.key(), header.values());
            }
        }
        final String body = response.getBodyAsString();
        if (body != null && !body.isEmpty()) {
            builder.withBody(body);
        }
        return builder.build();
    }
}
