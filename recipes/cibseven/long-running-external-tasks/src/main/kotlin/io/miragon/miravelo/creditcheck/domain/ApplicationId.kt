package io.miragon.miravelo.creditcheck.domain

/** Names the leasing application whose applicant is checked; the process instance carries it as business key. */
@JvmInline
value class ApplicationId(val value: String) {
    init {
        require(value.isNotBlank()) { "An application id must not be blank" }
    }
}
