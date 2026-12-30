package io.miragon.miravelo.creditcheck.adapter.outbound.db

import io.miragon.miravelo.creditcheck.application.port.outbound.CreditCheckRepository
import io.miragon.miravelo.creditcheck.domain.ApplicationId
import io.miragon.miravelo.creditcheck.domain.CreditCheck
import io.miragon.miravelo.creditcheck.domain.CreditCheckOutcome
import io.miragon.miravelo.creditcheck.domain.CreditCheckRequestId
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Component

/** Keeps the credit checks in `credit_checks`, in the transaction of the calling service. */
@Component
class CreditCheckPersistenceAdapter(private val jdbc: JdbcClient) : CreditCheckRepository {

    override fun findById(requestId: CreditCheckRequestId): CreditCheck? =
        jdbc.sql("SELECT request_id, application_id, outcome FROM credit_checks WHERE request_id = ?")
            .param(requestId.value)
            .query { row, _ ->
                CreditCheck(
                    CreditCheckRequestId(row.getString("request_id")),
                    ApplicationId(row.getString("application_id")),
                    row.getString("outcome")?.let(CreditCheckOutcome::valueOf),
                )
            }
            .optional().orElse(null)

    override fun save(creditCheck: CreditCheck) {
        jdbc.sql("MERGE INTO credit_checks (request_id, application_id, outcome) KEY (request_id) VALUES (:requestId, :applicationId, :outcome)")
            .param("requestId", creditCheck.requestId.value)
            .param("applicationId", creditCheck.applicationId.value)
            .param("outcome", creditCheck.outcome?.name)
            .update()
    }
}
