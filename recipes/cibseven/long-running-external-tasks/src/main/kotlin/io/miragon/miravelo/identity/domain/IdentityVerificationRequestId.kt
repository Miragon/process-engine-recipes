package io.miragon.miravelo.identity.domain

/**
 * Names one verification towards the ident service, as its idempotency key. The worker uses the id of the external
 * task, so a verification repeated after a failure or a lost lock keeps its key and yields the same result.
 */
@JvmInline
value class IdentityVerificationRequestId(val value: String) {
    init {
        require(value.isNotBlank()) { "An identity verification request id must not be blank" }
    }
}
