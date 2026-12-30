package io.miragon.miravelo.creditcheck.application.port.outbound

import io.miragon.miravelo.creditcheck.domain.CreditCheck
import io.miragon.miravelo.creditcheck.domain.CreditCheckRequestId

interface CreditCheckRepository {
    fun findById(requestId: CreditCheckRequestId): CreditCheck?

    fun save(creditCheck: CreditCheck)
}
