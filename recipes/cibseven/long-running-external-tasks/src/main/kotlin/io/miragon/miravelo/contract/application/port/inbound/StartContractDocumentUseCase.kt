package io.miragon.miravelo.contract.application.port.inbound

import io.miragon.miravelo.contract.domain.ApplicationId

fun interface StartContractDocumentUseCase {
    /** Starts creating the contract document for [applicationId] and returns the process instance id. */
    fun startContractDocument(applicationId: ApplicationId): String
}
