package io.miragon.miravelo.identity.application.port.inbound

import io.miragon.miravelo.identity.domain.ApplicationId

fun interface StartIdentityVerificationUseCase {
    /** Starts the identity verification for [applicationId] and returns the process instance id. */
    fun startVerification(applicationId: ApplicationId): String
}
