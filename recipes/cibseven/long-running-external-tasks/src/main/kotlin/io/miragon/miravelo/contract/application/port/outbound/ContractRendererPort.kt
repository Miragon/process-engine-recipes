package io.miragon.miravelo.contract.application.port.outbound

import io.miragon.miravelo.contract.domain.ApplicationId
import io.miragon.miravelo.contract.domain.DocumentId

fun interface ContractRendererPort {
    /** Renders and stores the contract of [applicationId] and returns only when it is done, which takes minutes. */
    fun render(applicationId: ApplicationId): DocumentId
}
