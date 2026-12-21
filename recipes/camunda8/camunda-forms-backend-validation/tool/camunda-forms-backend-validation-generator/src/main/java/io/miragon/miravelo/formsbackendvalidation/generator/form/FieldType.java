package io.miragon.miravelo.formsbackendvalidation.generator.form;

import java.util.Arrays;
import java.util.Optional;

/**
 * The input components the generator supports (a whitelist), with the Java type of their value. The names are the
 * constants of the runtime's {@code FieldType} in the generated code. Options of {@link #RADIO} and {@link #SELECT}
 * become an enum per field.
 */
public enum FieldType {
    TEXTFIELD("textfield", "String"),
    TEXTAREA("textarea", "String"),
    NUMBER("number", "java.math.BigDecimal"),
    CHECKBOX("checkbox", "Boolean"),
    RADIO("radio", ""),
    SELECT("select", ""),
    DATE("datetime", "java.time.LocalDate");

    private final String componentType;
    private final String javaType;

    FieldType(final String componentType, final String javaType) {
        this.componentType = componentType;
        this.javaType = javaType;
    }

    /** The {@code type} of the form component. */
    public String componentType() {
        return componentType;
    }

    /** The Java type of the value; empty for option fields, whose type is the generated enum. */
    public String javaType() {
        return javaType;
    }

    public boolean hasOptions() {
        return this == RADIO || this == SELECT;
    }

    /** The field type of an input component, empty when the generator does not support it. */
    public static Optional<FieldType> ofComponentType(final String componentType) {
        return Arrays.stream(values())
                .filter(type -> type.componentType.equals(componentType))
                .findFirst();
    }
}
