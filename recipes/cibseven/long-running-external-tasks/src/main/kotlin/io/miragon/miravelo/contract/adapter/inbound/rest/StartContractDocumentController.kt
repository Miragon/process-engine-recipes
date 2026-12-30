package io.miragon.miravelo.contract.adapter.inbound.rest

import io.miragon.miravelo.contract.application.port.inbound.StartContractDocumentUseCase
import io.miragon.miravelo.contract.domain.ApplicationId
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/contract-documents")
class StartContractDocumentController(private val useCase: StartContractDocumentUseCase) {

    @PostMapping
    fun startContractDocument(@RequestBody input: StartContractDocumentInput): ResponseEntity<ContractDocumentStartedDto> {
        val processInstanceId = useCase.startContractDocument(ApplicationId(input.applicationId))
        return ResponseEntity.status(HttpStatus.CREATED).body(ContractDocumentStartedDto(processInstanceId))
    }

    data class StartContractDocumentInput(val applicationId: String)

    data class ContractDocumentStartedDto(val processInstanceId: String)
}
