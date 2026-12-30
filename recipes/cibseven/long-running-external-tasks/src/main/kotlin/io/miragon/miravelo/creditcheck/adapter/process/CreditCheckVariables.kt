package io.miragon.miravelo.creditcheck.adapter.process

/** The process variables of credit-check.bpmn that the code reads or writes. */
object CreditCheckVariables {
    /** Written by the worker when the request is sent; the result is correlated by it. */
    const val REQUEST_ID = "creditCheckRequestId"

    /** Written at the start; the timer on the receive task fires at this point in time. */
    const val REPLY_DEADLINE = "creditCheckReplyDeadline"

    /** Written when the result is correlated. */
    const val OUTCOME = "creditCheckOutcome"
}
