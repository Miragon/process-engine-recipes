package io.miragon.miravelo.formsbackendvalidation.runtime.contract;

/** The required checks of the generated submission records, matching the required rule of form-js per type. */
public final class Submissions {

    private Submissions() {}

    public static void requireValue(final Object value, final FieldKey key, final FormId formId) {
        if (value == null) {
            throw missing(key, formId);
        }
    }

    public static void requireText(final String value, final FieldKey key, final FormId formId) {
        if (value == null || value.isEmpty()) {
            throw missing(key, formId);
        }
    }

    /** form-js treats an unchecked required checkbox as missing. */
    public static void requireChecked(final Boolean value, final FieldKey key, final FormId formId) {
        if (!Boolean.TRUE.equals(value)) {
            throw missing(key, formId);
        }
    }

    private static IllegalArgumentException missing(final FieldKey key, final FormId formId) {
        return new IllegalArgumentException(key + " is required by " + formId);
    }
}
