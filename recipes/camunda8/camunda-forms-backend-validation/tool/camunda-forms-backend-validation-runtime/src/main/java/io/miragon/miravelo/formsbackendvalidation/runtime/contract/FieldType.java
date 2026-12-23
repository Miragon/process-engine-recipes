package io.miragon.miravelo.formsbackendvalidation.runtime.contract;

/** The input components a generated form contract supports; the generator writes these constants. */
public enum FieldType {
    TEXTFIELD,
    TEXTAREA,
    NUMBER,
    CHECKBOX,
    RADIO,
    SELECT,
    DATE;

    public boolean isText() {
        return this == TEXTFIELD || this == TEXTAREA;
    }

    public boolean hasOptions() {
        return this == RADIO || this == SELECT;
    }
}
