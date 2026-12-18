package io.miragon.miravelo.payment.domain

/**
 * Names one account verification towards the bank, as its idempotency key, and its result back to the process. The
 * worker uses the id of the external task.
 */
@JvmInline
value class AccountVerificationRequestId(val value: String) {
    init {
        require(value.isNotBlank()) { "An account verification request id must not be blank" }
    }
}
