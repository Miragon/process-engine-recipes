package io.miragon.miravelo.identity.domain

/** Names the leasing application whose applicant is verified; the process instance carries it as business key. */
@JvmInline
value class ApplicationId(val value: String) {
    init {
        require(value.isNotBlank()) { "An application id must not be blank" }
    }
}
