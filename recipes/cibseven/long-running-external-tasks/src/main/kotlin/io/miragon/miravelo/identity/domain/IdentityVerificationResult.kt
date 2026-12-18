package io.miragon.miravelo.identity.domain

/** Whether the ID document is genuine and shows the person in the selfie. */
enum class IdentityVerificationResult {
    VERIFIED,
    REJECTED,
}
