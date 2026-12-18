package io.miragon.miravelo.payment

import io.miragon.miravelo.ServiceTest
import io.miragon.miravelo.payment.adapter.process.AccountVerificationProcessApi.FlowNodes
import io.miragon.miravelo.payment.adapter.process.PaymentVariables
import io.miragon.miravelo.payment.domain.AccountVerificationResult.VERIFIED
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
import org.springframework.web.client.ResourceAccessException
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.CountDownLatch

/**
 * Route C: the worker completes its task at once and this service calls the bank and correlates the result itself.
 * Drives the service through its REST API with the real worker; the engine API is used to look at the process and to
 * fire the deadline timer.
 */
@ServiceTest
class PaymentRouteTest {

    @Autowired private lateinit var api: AccountVerificationApi
    @Autowired private lateinit var bank: ScriptedBank
    @Autowired private lateinit var runtimeService: RuntimeService
    @Autowired private lateinit var externalTaskService: ExternalTaskService
    @Autowired private lateinit var managementService: ManagementService
    @Autowired private lateinit var historyService: HistoryService

    @Value("\${camunda.bpm.client.lock-duration}")
    private var lockDurationMillis: Long = 0

    @AfterEach
    fun resetBank() {
        bank.reset()
    }

    @Test
    fun `the worker completes at once, no external task exists while the bank works, and the result arrives later`() {
        val processInstanceId = api.startAccountVerification("DE02120300000000202051")

        awaitWaitingForResult(processInstanceId)
        await atMost Duration.ofSeconds(5) untilAsserted { assertThat(bank.requests).hasSize(1) }
        assertThat(requestingTime(processInstanceId)).isLessThan(Duration.ofMillis(lockDurationMillis))
        assertThat(externalTaskService.createExternalTaskQuery().processInstanceId(processInstanceId).count())
            .describedAs("no external task, so no lock, while the bank works").isZero()

        awaitEndedAt(processInstanceId, FlowNodes.EndEventAccountVerified.ELEMENT_ID)
        assertThat(result(processInstanceId)).isEqualTo("VERIFIED")
        assertThat(bank.requests).describedAs("asked exactly once").hasSize(1)
    }

    @Test
    fun `five verifications at once all wait for their result within two seconds`() {
        val bankAnswers = CountDownLatch(1)
        bank.onVerify { _, _ ->
            bankAnswers.await()
            VERIFIED
        }

        val processInstanceIds = (1..5).map { api.startAccountVerification("DE0212030000000020205$it") }
        try {
            await atMost Duration.ofSeconds(2) untilAsserted {
                processInstanceIds.forEach { assertThat(isWaitingForResult(it)).describedAs(it).isTrue() }
            }
        } finally {
            bankAnswers.countDown()
        }

        processInstanceIds.forEach { awaitEndedAt(it, FlowNodes.EndEventAccountVerified.ELEMENT_ID) }
    }

    @Test
    fun `when the bank cannot be reached the process keeps waiting until its deadline needs a person`() {
        bank.onVerify { _, _ -> throw ResourceAccessException("I/O error on POST request: Connection refused") }
        val startedAt = Instant.now()

        val processInstanceId = api.startAccountVerification("DE02100500000054540402")

        await atMost Duration.ofSeconds(10) untilAsserted { assertThat(bank.requests).hasSize(3) }
        assertThat(isWaitingForResult(processInstanceId)).isTrue()
        val deadlineTimer = managementService.createJobQuery().processInstanceId(processInstanceId).timers().singleResult()
        assertThat(deadlineTimer.duedate.toInstant())
            .isCloseTo(startedAt.plus(Duration.ofMinutes(10)), within(1, ChronoUnit.MINUTES))

        managementService.executeJob(deadlineTimer.id) // the ten minutes pass

        awaitEndedAt(processInstanceId, FlowNodes.EndEventManualVerificationNeeded.ELEMENT_ID)
        assertThat(result(processInstanceId)).isNull()
    }

    private fun isWaitingForResult(processInstanceId: String): Boolean =
        runtimeService.createExecutionQuery().processInstanceId(processInstanceId)
            .activityId(FlowNodes.ReceiveTaskReceiveAccountVerification.ELEMENT_ID).count() == 1L

    private fun awaitWaitingForResult(processInstanceId: String) {
        await atMost Duration.ofSeconds(10) untilAsserted { assertThat(isWaitingForResult(processInstanceId)).isTrue() }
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
            .activityId(FlowNodes.ServiceTaskRequestAccountVerification.ELEMENT_ID).singleResult()
        return Duration.ofMillis(requesting.durationInMillis)
    }

    private fun result(processInstanceId: String): Any? =
        historyService.createHistoricVariableInstanceQuery().processInstanceId(processInstanceId)
            .variableName(PaymentVariables.RESULT).singleResult()?.value
}
