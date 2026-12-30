package io.miragon.miravelo.creditcheck.domain

/**
 * Names one credit check request towards the credit agency and its result back. The worker uses the id of the
 * external task, so a request sent again after a lost lock keeps its id and the agency can recognise it.
 */
@JvmInline
value class CreditCheckRequestId(val value: String) {
    init {
        require(value.isNotBlank()) { "A credit check request id must not be blank" }
    }
}
