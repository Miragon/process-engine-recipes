package io.miragon.miravelo.templates.openapi;

import io.miragon.miravelo.templates.openapi.config.GeneratorConfig;
import java.io.File;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.List;
import java.util.Objects;

/** Test fixtures shared by the generator tests: the mini spec, its operations and a config for it. */
public final class TestSpecs {

    public static final String ID_PREFIX = "Mini-";
    public static final String GET_THING = "getThing";
    public static final String CREATE_THING = "createThing";
    public static final String LIST_THINGS = "listThings";
    public static final String ARCHIVE_THING = "archiveThing";
    public static final String TOUCH_THING = "touchThing";
    public static final String GET_STATS = "getStats";
    public static final String GET_TREE = "getTree";

    private TestSpecs() {}

    /** {@code src/test/resources/mini-spec.json}, resolved through the classpath. */
    public static File miniSpec() {
        final URL spec = Objects.requireNonNull(
                TestSpecs.class.getResource("/mini-spec.json"), "mini-spec.json is not on the test classpath");
        try {
            return new File(spec.toURI());
        } catch (final URISyntaxException e) {
            throw new IllegalStateException("mini-spec.json is not on the test classpath", e);
        }
    }

    public static final String BASE_URL = "=camunda.secrets.BASE_URL";
    public static final int CONNECTION_TIMEOUT_SECONDS = 5;
    public static final int READ_TIMEOUT_SECONDS = 9;
    public static final String ERROR_EXPRESSION =
            "=if error.code = \"404\" then bpmnError(\"THING_UNKNOWN\", error.message) else null";

    public static GeneratorConfig miniConfig(final GeneratorConfig.Authentication authentication) {
        return new GeneratorConfig(
                ID_PREFIX,
                BASE_URL,
                authentication,
                "PT7S",
                CONNECTION_TIMEOUT_SECONDS,
                READ_TIMEOUT_SECONDS,
                ERROR_EXPRESSION,
                List.of(GET_THING, CREATE_THING, LIST_THINGS, ARCHIVE_THING, TOUCH_THING, GET_STATS, GET_TREE));
    }
}
