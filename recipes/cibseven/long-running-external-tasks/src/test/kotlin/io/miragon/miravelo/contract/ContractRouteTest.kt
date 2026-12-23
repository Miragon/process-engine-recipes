package io.miragon.miravelo.contract

import io.miragon.miravelo.ServiceTest
import io.miragon.miravelo.contract.adapter.process.ContractDocumentProcessApi.FlowNodes
import io.miragon.miravelo.contract.adapter.process.ContractVariables
import io.miragon.miravelo.contract.application.port.outbound.ContractDocumentRepository
import io.miragon.miravelo.contract.domain.ApplicationId
import io.miragon.miravelo.contract.domain.ContractDocumentRequestId
import io.miragon.miravelo.contract.domain.DocumentId
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.awaitility.kotlin.atMost
import org.awaitility.kotlin.await
import org.awaitility.kotlin.untilAsserted
import org.cibseven.bpm.engine.ExternalTaskService
import org.cibseven.bpm.engine.HistoryService
import org.cibseven.bpm.engine.ManagementService
import org.cibseven.bpm.engine.RuntimeService
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.CountDownLatch

/**
 * Route C: the worker completes its task at once and starts a thread that renders the contract document and
 * correlates it itself. Drives the service through its REST API with the real worker; the engine API is used to look
 * at the process and to fire the deadline timer.
 */
@ServiceTest
class ContractRouteTest {

    @Autowired private lateinit var api: ContractDocumentApi
    @Autowired private lateinit var renderer: ScriptedContractRenderer
    @Autowired private lateinit var repository: ContractDocumentRepository
    @Autowired private lateinit var runtimeService: RuntimeService
    @Autowired private lateinit var externalTaskService: ExternalTaskService
    @Autowired private lateinit var managementService: ManagementService
    @Autowired private lateinit var historyService: HistoryService

    @Value("\${camunda.bpm.client.lock-duration}")
    private var lockDurationMillis: Long = 0

    @AfterEach
    fun resetRenderer() {
        renderer.reset()
    }

    @Test
    fun `the service task ends at once, no external task exists while the thread renders, and the thread correlates the document`() {
        val processInstanceId = api.startContractDocument("APP-C-1")

        awaitWaitingForDocument(processInstanceId)
        await atMost Duration.ofSeconds(5) untilAsserted { assertThat(renderer.renderings).hasSize(1) }
        assertThat(requestingTime(processInstanceId)).isLessThan(Duration.ofMillis(lockDurationMillis))
        assertThat(externalTaskService.createExternalTaskQuery().processInstanceId(processInstanceId).count())
            .describedAs("no external task, so no lock, while the thread renders").isZero()

        awaitEndedAt(processInstanceId, FlowNodes.EndEventContractDocumentCreated.ELEMENT_ID)
        val documentId = variable(processInstanceId, ContractVariables.DOCUMENT_ID) as String
        val requestId = ContractDocumentRequestId(variable(processInstanceId, ContractVariables.REQUEST_ID) as String)
        assertThat(repository.findById(requestId)?.documentId).describedAs("stored").isEqualTo(DocumentId(documentId))
        assertThat(renderer.renderings).describedAs("rendered exactly once").containsExactly(ApplicationId("APP-C-1"))
    }

    @Test
    fun `five documents at once all wait for their thread within two seconds`() {
        val renderingMayEnd = CountDownLatch(1)
        renderer.onRender { applicationId ->
            renderingMayEnd.await()
            DocumentId("contracts/${applicationId.value}.pdf")
        }

        val processInstanceIds = (1..5).map { api.startContractDocument("APP-C-MANY-$it") }
        try {
            await atMost Duration.ofSeconds(2) untilAsserted {
                processInstanceIds.forEach { assertThat(isWaitingForDocument(it)).describedAs(it).isTrue() }
            }
        } finally {
            renderingMayEnd.countDown()
        }

        processInstanceIds.forEach { awaitEndedAt(it, FlowNodes.EndEventContractDocumentCreated.ELEMENT_ID) }
    }

    @Test
    fun `when the rendering fails the process keeps waiting until its deadline hands the contract to a person`() {
        renderer.onRender { throw IllegalStateException("The template of the contract is missing") }
        val startedAt = Instant.now()

        val processInstanceId = api.startContractDocument("APP-C-FAIL")

        await atMost Duration.ofSeconds(10) untilAsserted { assertThat(renderer.renderings).hasSize(1) }
        assertThat(isWaitingForDocument(processInstanceId)).isTrue()
        val deadlineTimer = managementService.createJobQuery().processInstanceId(processInstanceId).timers().singleResult()
        assertThat(deadlineTimer.duedate.toInstant())
            .isCloseTo(startedAt.plus(Duration.ofMinutes(10)), within(1, ChronoUnit.MINUTES))

        managementService.executeJob(deadlineTimer.id) // the ten minutes pass

        awaitEndedAt(processInstanceId, FlowNodes.EndEventContractPreparedManually.ELEMENT_ID)
        assertThat(variable(processInstanceId, ContractVariables.DOCUMENT_ID)).isNull()
        assertThat(renderer.renderings).describedAs("rendered once, not repeated").hasSize(1)
    }

    private fun isWaitingForDocument(processInstanceId: String): Boolean =
        runtimeService.createExecutionQuery().processInstanceId(processInstanceId)
            .activityId(FlowNodes.ReceiveTaskReceiveContractDocument.ELEMENT_ID).count() == 1L

    private fun awaitWaitingForDocument(processInstanceId: String) {
        await atMost Duration.ofSeconds(10) untilAsserted { assertThat(isWaitingForDocument(processInstanceId)).isTrue() }
    }

    private fun awaitEndedAt(processInstanceId: String, endEventId: String) {
        await atMost Duration.ofSeconds(20) untilAsserted {
            val ended = historyService.createHistoricActivityInstanceQuery().processInstanceId(processInstanceId)
                .activityId(endEventId).finished().count()
            assertThat(ended).isOne()
        }
    }

    private fun requestingTime(processInstanceId: String): Duration {
        val requesting = historyService.createHistoricActivityInstanceQuery().processInstanceId(processInstanceId)
            .activityId(FlowNodes.ServiceTaskRequestContractDocument.ELEMENT_ID).singleResult()
        return Duration.ofMillis(requesting.durationInMillis)
    }

    private fun variable(processInstanceId: String, name: String): Any? =
        historyService.createHistoricVariableInstanceQuery().processInstanceId(processInstanceId)
            .variableName(name).singleResult()?.value
}
