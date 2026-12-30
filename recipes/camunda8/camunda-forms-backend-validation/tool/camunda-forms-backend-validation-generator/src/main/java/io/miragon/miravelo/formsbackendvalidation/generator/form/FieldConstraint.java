package io.miragon.miravelo.formsbackendvalidation.generator.form;

import java.math.BigDecimal;

/** A static {@code validate} rule of a form field besides {@code required}. */
public sealed interface FieldConstraint {

    record MinLength(int length) implements FieldConstraint {}

    record MaxLength(int length) implements FieldConstraint {}

    record Min(BigDecimal value) implements FieldConstraint {}

    record Max(BigDecimal value) implements FieldConstraint {}

    /** A regular expression the value must contain a match of (form-js tests with {@code RegExp.test}). */
    record Pattern(String regex) implements FieldConstraint {}
}
