package io.miragon.miravelo.templates.openapi.template;

/** Property ids, groups and values of the REST outbound connector template the official generator produces. */
public final class ConnectorProperties {

    public static final String AUTHENTICATION_TYPE = "authentication.type";
    public static final String AUTHENTICATION_USERNAME = "authentication.username";
    public static final String AUTHENTICATION_PASSWORD = "authentication.password";
    public static final String AUTHENTICATION_TOKEN = "authentication.token";
    public static final String BASE_URL = "baseUrl";
    public static final String OPERATION_ID = "operationId";
    public static final String OPERATION_PATH = "operationPath";
    public static final String BODY = "body";
    public static final String URL = "url";
    public static final String RETRY_BACKOFF = "retryBackoff";
    public static final String ERROR_EXPRESSION = "errorExpression";
    public static final String CONNECTION_TIMEOUT = "connectionTimeoutInSeconds";
    public static final String READ_TIMEOUT = "readTimeoutInSeconds";

    public static final String GROUP_AUTHENTICATION = "authentication";
    public static final String GROUP_SERVER = "server";
    public static final String GROUP_PARAMETERS = "parameters";
    public static final String GROUP_REQUEST_BODY = "requestBody";
    public static final String GROUP_TIMEOUT = "timeout";

    /** Values of {@link #AUTHENTICATION_TYPE}. */
    public static final String NO_AUTH = "noAuth";

    public static final String BASIC_AUTH = "basic";

    public static final String BEARER_AUTH = "bearer";

    /** The generator's placeholder for a missing request body; not valid FEEL. */
    public static final String EMPTY_FEEL_EXPRESSION = "=";

    private ConnectorProperties() {}
}
