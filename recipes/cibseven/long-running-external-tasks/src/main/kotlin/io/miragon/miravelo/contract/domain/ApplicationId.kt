package io.miragon.miravelo.contract.domain

/** Names the leasing application whose contract is created; the process instance carries it as business key. */
@JvmInline
value class ApplicationId(val value: String) {
    init {
        require(value.isNotBlank()) { "An application id must not be blank" }
    }
}
