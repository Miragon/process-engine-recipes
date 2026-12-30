package io.miragon.miravelo.formsbackendvalidation.runtime.dispatch;

import java.util.Map;

/** Binds checked form values to the generated submission record, e.g. with a Jackson mapper's {@code convertValue}. */
@FunctionalInterface
public interface SubmissionBinder {

    <S> S bind(Map<String, Object> values, Class<S> type);
}
