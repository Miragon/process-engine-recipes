package io.miragon.miravelo.creditcheck.application.port.outbound

import io.miragon.miravelo.creditcheck.domain.ApplicationId
import io.miragon.miravelo.creditcheck.domain.CreditCheckRequestId

fun interface CreditAgencyPort {
    /**
     * Hands the request to the agency and returns without waiting for the result, which arrives later on its own.
     * The agency must accept the same [requestId] twice: a worker that loses its lock sends the request again.
     */
    fun requestCreditCheck(requestId: CreditCheckRequestId, applicationId: ApplicationId)
}
