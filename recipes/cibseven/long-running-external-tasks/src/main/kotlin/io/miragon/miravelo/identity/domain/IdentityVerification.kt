package io.miragon.miravelo.identity.domain

/** The result of one verification of an applicant's identity. */
data class IdentityVerification(
    val requestId: IdentityVerificationRequestId,
    val applicationId: ApplicationId,
    val result: IdentityVerificationResult,
)
