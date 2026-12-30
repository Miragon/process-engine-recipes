package io.miragon.miravelo.formsbackendvalidation.runtime.validation;

/** What is wrong with a submitted value. {@link #value()} is the code the API sends and the UI turns into a text. */
public enum ViolationCode {
    REQUIRED("required"),
    MIN_LENGTH("minLength"),
    MAX_LENGTH("maxLength"),
    MIN("min"),
    MAX("max"),
    PATTERN("pattern"),
    INVALID_OPTION("invalidOption"),
    INVALID_TYPE("invalidType"),
    HIDDEN("hidden"),
    UNKNOWN("unknown");

    private final String value;

    ViolationCode(final String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    @Override
    public String toString() {
        return value;
    }
}
