package io.miragon.miravelo.contract.adapter.outbound.renderer

import io.miragon.miravelo.contract.application.port.outbound.ContractRendererPort
import io.miragon.miravelo.contract.domain.ApplicationId
import io.miragon.miravelo.contract.domain.DocumentId
import org.springframework.stereotype.Component
import java.util.UUID

/**
 * Stands in for the rendering of the contract PDF with all its annexes, work this service does itself and that takes
 * minutes: it waits `contract-renderer.rendering-time` and returns where the document is stored.
 */
@Component
class ContractRendererAdapter(private val properties: ContractRendererProperties) : ContractRendererPort {

    override fun render(applicationId: ApplicationId): DocumentId {
        Thread.sleep(properties.renderingTime)
        return DocumentId("contracts/${applicationId.value}/${UUID.randomUUID()}.pdf")
    }
}
