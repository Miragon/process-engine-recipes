package io.miragon.miravelo.payment.application.port.inbound

import io.miragon.miravelo.payment.domain.Iban

fun interface StartAccountVerificationUseCase {
    /** Starts an account verification for [iban] and returns the process instance id. */
    fun startAccountVerification(iban: Iban): String
}
