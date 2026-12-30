package io.miragon.miravelo.creditcheck.application.port.inbound

import io.miragon.miravelo.creditcheck.domain.ApplicationId
import io.miragon.miravelo.creditcheck.domain.CreditCheckRequestId

fun interface RequestCreditCheckUseCase {
    /**
     * The send half of send-and-reply: hands the request to the credit agency and returns without waiting for the
     * result. Throws when the agency does not accept the request.
     */
    fun requestCreditCheck(requestId: CreditCheckRequestId, applicationId: ApplicationId)
}
