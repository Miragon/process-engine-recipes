package io.miragon.miravelo.contract.application.service

import io.miragon.miravelo.contract.application.port.inbound.StartContractDocumentUseCase
import io.miragon.miravelo.contract.application.port.outbound.ContractDocumentProcess
import io.miragon.miravelo.contract.domain.ApplicationId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
@Transactional
class StartContractDocumentService(
    private val contractDocumentProcess: ContractDocumentProcess,
) : StartContractDocumentUseCase {

    override fun startContractDocument(applicationId: ApplicationId): String = contractDocumentProcess.start(applicationId)
}
