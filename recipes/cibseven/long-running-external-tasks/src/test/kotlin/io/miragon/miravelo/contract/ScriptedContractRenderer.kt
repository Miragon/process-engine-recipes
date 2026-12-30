package io.miragon.miravelo.contract

import io.miragon.miravelo.contract.adapter.outbound.renderer.ContractRendererAdapter
import io.miragon.miravelo.contract.application.port.outbound.ContractRendererPort
import io.miragon.miravelo.contract.domain.ApplicationId
import io.miragon.miravelo.contract.domain.DocumentId
import org.springframework.boot.test.context.TestComponent
import org.springframework.context.annotation.Primary
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Sits in front of the renderer: records every rendering and by default passes it on to the renderer, which takes
 * three lock durations. A test may script another reaction.
 */
@TestComponent
@Primary
class ScriptedContractRenderer(private val rendererAdapter: ContractRendererAdapter) : ContractRendererPort {

    private val receivedRenderings = CopyOnWriteArrayList<ApplicationId>()

    @Volatile
    private var onRender: (ApplicationId) -> DocumentId = rendererAdapter::render

    val renderings: List<ApplicationId>
        get() = receivedRenderings.toList()

    fun onRender(reaction: (ApplicationId) -> DocumentId) {
        onRender = reaction
    }

    fun reset() {
        receivedRenderings.clear()
        onRender = rendererAdapter::render
    }

    override fun render(applicationId: ApplicationId): DocumentId {
        receivedRenderings += applicationId
        return onRender(applicationId)
    }
}
