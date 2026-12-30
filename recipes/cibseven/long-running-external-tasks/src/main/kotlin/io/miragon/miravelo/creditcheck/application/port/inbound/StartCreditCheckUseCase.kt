package io.miragon.miravelo.creditcheck.application.port.inbound

import io.miragon.miravelo.creditcheck.domain.ApplicationId

fun interface StartCreditCheckUseCase {
    /** Starts a credit check for [applicationId] and returns the process instance id. */
    fun startCreditCheck(applicationId: ApplicationId): String
}
