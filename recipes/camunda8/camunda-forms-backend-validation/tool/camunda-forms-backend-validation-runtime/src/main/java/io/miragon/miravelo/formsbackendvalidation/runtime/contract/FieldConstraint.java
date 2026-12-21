package io.miragon.miravelo.formsbackendvalidation.runtime.contract;

import java.math.BigDecimal;

/** A static {@code validate} rule of a form field besides {@code required}, with the semantics of form-js. */
public sealed interface FieldConstraint {

    /** Length of the trimmed text. */
    record MinLength(int length) implements FieldConstraint {}

    /** Length of the trimmed text. */
    record MaxLength(int length) implements FieldConstraint {}

    record Min(BigDecimal value) implements FieldConstraint {}

    record Max(BigDecimal value) implements FieldConstraint {}

    /** The text must contain a match (form-js tests with {@code RegExp.test}, not a full match). */
    record Pattern(String regex) implements FieldConstraint {}
}
