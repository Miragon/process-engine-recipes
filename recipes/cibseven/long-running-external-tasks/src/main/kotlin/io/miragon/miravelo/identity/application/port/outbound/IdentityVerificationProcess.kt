package io.miragon.miravelo.identity.application.port.outbound

import io.miragon.miravelo.identity.domain.ApplicationId

fun interface IdentityVerificationProcess {
    /** Starts the identity verification process for [applicationId] and returns the process instance id. */
    fun start(applicationId: ApplicationId): String
}
