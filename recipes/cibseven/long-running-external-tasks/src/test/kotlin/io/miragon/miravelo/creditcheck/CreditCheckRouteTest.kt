package io.miragon.miravelo.creditcheck

import io.miragon.miravelo.ServiceTest
import io.miragon.miravelo.creditcheck.adapter.process.CreditCheckProcessApi.FlowNodes
import io.miragon.miravelo.creditcheck.adapter.process.CreditCheckVariables
import io.miragon.miravelo.creditcheck.application.port.outbound.CreditCheckRepository
import io.miragon.miravelo.creditcheck.domain.CreditCheckOutcome.APPROVED
import io.miragon.miravelo.creditcheck.domain.CreditCheckOutcome.DECLINED
import io.miragon.miravelo.creditcheck.domain.CreditCheckRequestId
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.awaitility.kotlin.atMost
import org.awaitility.kotlin.await
import org.awaitility.kotlin.untilAsserted
import org.cibseven.bpm.engine.ExternalTaskService
import org.cibseven.bpm.engine.HistoryService
import org.cibseven.bpm.engine.ManagementService
import org.cibseven.bpm.engine.RuntimeService
import org.cibseven.bpm.engine.externaltask.ExternalTask
import org.cibseven.bpm.engine.impl.util.ClockUtil
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * Drives the service through its REST API with the real worker. The engine API is used only to look at the process
 * and, as a stand-in for passing time, to move the engine clock or fire the deadline timer.
 */
@ServiceTest
class CreditCheckRouteTest {

    @Autowired private lateinit var api: CreditCheckApi
    @Autowired private lateinit var creditAgency: ScriptedCreditAgency
    @Autowired private lateinit var repository: CreditCheckRepository
    @Autowired private lateinit var runtimeService: RuntimeService
    @Autowired private lateinit var externalTaskService: ExternalTaskService
    @Autowired private lateinit var managementService: ManagementService
    @Autowired private lateinit var historyService: HistoryService

    @Value("\${camunda.bpm.client.lock-duration}")
    private var lockDurationMillis: Long = 0

    @AfterEach
    fun resetClockAndAgency() {
        ClockUtil.reset()
        creditAgency.reset()
    }

    @Test
    fun `the worker completes its task at once and the process waits for a result that arrives long after the lock`() {
        val processInstanceId = api.startCreditCheck("APP-1")
        val requestId = awaitWaitingForResult(processInstanceId)

        assertThat(sendingTime(processInstanceId)).isLessThan(Duration.ofMillis(lockDurationMillis))
        assertThat(externalTaskService.createExternalTaskQuery().processInstanceId(processInstanceId).count())
            .describedAs("no external task, so no lock, while the process waits").isZero()

        ClockUtil.offset(Duration.ofMinutes(5).toMillis()) // 15 times the lock duration, half the reply timeout
        val receipt = api.deliverResult(requestId, APPROVED)

        assertThat(receipt).isEqualTo(CreditCheckApi.Receipt(HttpStatus.ACCEPTED, "CORRELATED"))
        awaitEndedAt(processInstanceId, FlowNodes.EndEventCreditCheckCompleted.ELEMENT_ID)
        assertThat(outcome(processInstanceId)).isEqualTo("APPROVED")
        assertThat(creditAgency.requests).describedAs("sent exactly once").containsExactly(requestId)
        assertThat(repository.findById(requestId)?.outcome).describedAs("stored").isEqualTo(APPROVED)
    }

    @Test
    fun `a result that arrives while the request is still being sent is refused until the process waits for it`() {
        var earlyReceipt: CreditCheckApi.Receipt? = null
        creditAgency.onRequest { requestId -> earlyReceipt = api.deliverResult(requestId, APPROVED) }

        val processInstanceId = api.startCreditCheck("APP-2")
        val requestId = awaitWaitingForResult(processInstanceId)

        assertThat(earlyReceipt).isEqualTo(CreditCheckApi.Receipt(HttpStatus.CONFLICT, "TOO_EARLY"))
        assertThat(api.deliverResult(requestId, APPROVED).handling).isEqualTo("CORRELATED")
        awaitEndedAt(processInstanceId, FlowNodes.EndEventCreditCheckCompleted.ELEMENT_ID)
    }

    @Test
    fun `a duplicate result is confirmed and changes nothing`() {
        val processInstanceId = api.startCreditCheck("APP-3")
        val requestId = awaitWaitingForResult(processInstanceId)
        assertThat(api.deliverResult(requestId, APPROVED).handling).isEqualTo("CORRELATED")

        val duplicate = api.deliverResult(requestId, DECLINED)

        assertThat(duplicate).isEqualTo(CreditCheckApi.Receipt(HttpStatus.ACCEPTED, "IGNORED"))
        awaitEndedAt(processInstanceId, FlowNodes.EndEventCreditCheckCompleted.ELEMENT_ID)
        assertThat(outcome(processInstanceId)).isEqualTo("APPROVED")
    }

    @Test
    fun `without a result the credit check times out at its deadline and ignores a late result`() {
        val startedAt = Instant.now()
        val processInstanceId = api.startCreditCheck("APP-4")
        val requestId = awaitWaitingForResult(processInstanceId)
        val deadlineTimer = managementService.createJobQuery().processInstanceId(processInstanceId).timers().singleResult()
        assertThat(deadlineTimer.duedate.toInstant())
            .isCloseTo(startedAt.plus(Duration.ofMinutes(10)), within(1, ChronoUnit.MINUTES))

        managementService.executeJob(deadlineTimer.id) // the ten minutes pass

        awaitEndedAt(processInstanceId, FlowNodes.EndEventCreditCheckTimedOut.ELEMENT_ID)
        assertThat(api.deliverResult(requestId, APPROVED).handling).isEqualTo("IGNORED")
        assertThat(outcome(processInstanceId)).isNull()
    }

    @Test
    fun `when the agency does not accept the request the worker reports a failure and the engine retries later`() {
        creditAgency.onRequest { error("The credit agency is unavailable") }

        val processInstanceId = api.startCreditCheck("APP-5")

        await atMost Duration.ofSeconds(10) untilAsserted {
            val externalTask: ExternalTask? =
                externalTaskService.createExternalTaskQuery().processInstanceId(processInstanceId).singleResult()
            assertThat(externalTask?.errorMessage).isEqualTo("The credit agency did not accept the request")
            assertThat(externalTask?.retries).isEqualTo(2)
        }
        runtimeService.deleteProcessInstance(processInstanceId, "test done")
    }

    @Test
    fun `a result for an unknown request is confirmed and ignored`() {
        val receipt = api.deliverResult(CreditCheckRequestId("unknown"), APPROVED)

        assertThat(receipt).isEqualTo(CreditCheckApi.Receipt(HttpStatus.ACCEPTED, "IGNORED"))
    }

    private fun awaitWaitingForResult(processInstanceId: String): CreditCheckRequestId {
        await atMost Duration.ofSeconds(10) untilAsserted {
            val waiting = runtimeService.createExecutionQuery().processInstanceId(processInstanceId)
                .activityId(FlowNodes.ReceiveTaskReceiveCreditCheckResult.ELEMENT_ID).count()
            assertThat(waiting).isOne()
        }
        return CreditCheckRequestId(runtimeService.getVariable(processInstanceId, CreditCheckVariables.REQUEST_ID) as String)
    }

    private fun awaitEndedAt(processInstanceId: String, endEventId: String) {
        await atMost Duration.ofSeconds(10) untilAsserted {
            val ended = historyService.createHistoricActivityInstanceQuery().processInstanceId(processInstanceId)
                .activityId(endEventId).finished().count()
            assertThat(ended).isOne()
        }
    }

    private fun sendingTime(processInstanceId: String): Duration {
        val sending = historyService.createHistoricActivityInstanceQuery().processInstanceId(processInstanceId)
            .activityId(FlowNodes.ServiceTaskRequestCreditCheck.ELEMENT_ID).singleResult()
        return Duration.ofMillis(sending.durationInMillis)
    }

    private fun outcome(processInstanceId: String): Any? =
        historyService.createHistoricVariableInstanceQuery().processInstanceId(processInstanceId)
            .variableName(CreditCheckVariables.OUTCOME).singleResult()?.value
}
