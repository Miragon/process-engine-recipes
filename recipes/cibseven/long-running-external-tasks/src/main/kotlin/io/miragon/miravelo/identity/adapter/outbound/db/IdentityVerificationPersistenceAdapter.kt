package io.miragon.miravelo.identity.adapter.outbound.db

import io.miragon.miravelo.identity.application.port.outbound.IdentityVerificationRepository
import io.miragon.miravelo.identity.domain.ApplicationId
import io.miragon.miravelo.identity.domain.IdentityVerification
import io.miragon.miravelo.identity.domain.IdentityVerificationRequestId
import io.miragon.miravelo.identity.domain.IdentityVerificationResult
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Component

/** Keeps the identity verifications in `identity_verifications`, in the transaction of the calling service. */
@Component
class IdentityVerificationPersistenceAdapter(private val jdbc: JdbcClient) : IdentityVerificationRepository {

    override fun findById(requestId: IdentityVerificationRequestId): IdentityVerification? =
        jdbc.sql("SELECT request_id, application_id, result FROM identity_verifications WHERE request_id = ?")
            .param(requestId.value)
            .query { row, _ ->
                IdentityVerification(
                    IdentityVerificationRequestId(row.getString("request_id")),
                    ApplicationId(row.getString("application_id")),
                    IdentityVerificationResult.valueOf(row.getString("result")),
                )
            }
            .optional().orElse(null)

    override fun save(verification: IdentityVerification) {
        jdbc.sql("MERGE INTO identity_verifications (request_id, application_id, result) KEY (request_id) VALUES (?, ?, ?)")
            .params(verification.requestId.value, verification.applicationId.value, verification.result.name)
            .update()
    }
}
