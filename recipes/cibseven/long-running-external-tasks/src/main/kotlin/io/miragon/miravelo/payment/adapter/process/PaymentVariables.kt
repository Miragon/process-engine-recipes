package io.miragon.miravelo.payment.adapter.process

/** The process variables of account-verification.bpmn that the code reads or writes. */
object PaymentVariables {
    /** Written by the worker when it completes the task; the result is correlated by it. */
    const val REQUEST_ID = "accountVerificationRequestId"

    /** Written at the start; the timer on the receive task fires at this point in time. */
    const val DEADLINE = "accountVerificationDeadline"

    /** Written when the result is correlated. */
    const val RESULT = "accountVerificationResult"
}
