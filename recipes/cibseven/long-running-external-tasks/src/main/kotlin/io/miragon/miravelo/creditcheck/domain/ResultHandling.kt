package io.miragon.miravelo.creditcheck.domain

/** What became of a credit check result the agency delivered. */
enum class ResultHandling {
    /** The process waited for this request and continues with the result. */
    CORRELATED,

    /** The request is still being sent, so nothing waits for its result yet: the agency delivers it again later. */
    TOO_EARLY,

    /** Nothing waits for this request: the result is a duplicate, came after the deadline, or names no request. */
    IGNORED,
}
