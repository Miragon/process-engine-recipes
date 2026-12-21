package io.miragon.miravelo.templates.openapi.template;

/** Field names and enumerated values of the Camunda element template JSON schema used by the post-processing. */
public final class TemplateKeys {

    public static final String ID = "id";
    public static final String VERSION = "version";
    public static final String NAME = "name";
    public static final String LABEL = "label";
    public static final String DESCRIPTION = "description";
    public static final String GROUPS = "groups";
    public static final String PROPERTIES = "properties";
    public static final String TYPE = "type";
    public static final String VALUE = "value";
    public static final String GROUP = "group";
    public static final String BINDING = "binding";
    public static final String CHOICES = "choices";
    public static final String CONSTRAINTS = "constraints";
    public static final String FEEL = "feel";
    public static final String OPTIONAL = "optional";

    /** Constraint keys below {@link #CONSTRAINTS}. */
    public static final String NOT_EMPTY = "notEmpty";

    public static final String PATTERN = "pattern";
    public static final String MESSAGE = "message";

    /** Property types. */
    public static final String TYPE_HIDDEN = "Hidden";

    public static final String TYPE_DROPDOWN = "Dropdown";
    public static final String TYPE_STRING = "String";
    public static final String TYPE_NUMBER = "Number";

    /** Values of the {@link #FEEL} field. */
    public static final String FEEL_REQUIRED = "required";

    public static final String FEEL_STATIC = "static";

    /** The response contract of a REST template, read by the lint rule rest-result-matches-schema. */
    public static final String RESPONSE_SCHEMA = "x-response-schema";

    public static final String RESPONSE_SUCCESS = "success";
    public static final String RESPONSE_ERROR = "error";

    /** Binding types. */
    public static final String BINDING_ZEEBE_INPUT = "zeebe:input";

    private TemplateKeys() {}
}
