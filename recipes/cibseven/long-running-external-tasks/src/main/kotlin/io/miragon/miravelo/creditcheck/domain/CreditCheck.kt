package io.miragon.miravelo.creditcheck.domain

/** One credit check request to the agency, and its outcome once the agency has delivered it. */
data class CreditCheck(
    val requestId: CreditCheckRequestId,
    val applicationId: ApplicationId,
    val outcome: CreditCheckOutcome? = null,
) {
    /** Takes the outcome the agency delivered; a request is answered only once. */
    fun receive(outcome: CreditCheckOutcome): CreditCheck {
        check(this.outcome == null) { "Credit check ${requestId.value} has its outcome already" }
        return copy(outcome = outcome)
    }
}
