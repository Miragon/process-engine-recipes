package io.miragon.miravelo.identity

import io.miragon.miravelo.ServiceTest
import io.miragon.miravelo.creditcheck.CreditCheckApi
import io.miragon.miravelo.creditcheck.ScriptedCreditAgency
import io.miragon.miravelo.identity.adapter.process.IdentityVariables
import io.miragon.miravelo.identity.adapter.process.IdentityVerificationProcessApi.FlowNodes
import io.miragon.miravelo.identity.application.port.outbound.IdentityVerificationRepository
import io.miragon.miravelo.identity.domain.IdentityVerificationResult.VERIFIED
import org.assertj.core.api.Assertions.assertThat
import org.awaitility.Awaitility
import org.awaitility.kotlin.atMost
import org.awaitility.kotlin.await
import org.awaitility.kotlin.untilAsserted
import org.awaitility.kotlin.untilNotNull
import org.cibseven.bpm.engine.ExternalTaskService
import org.cibseven.bpm.engine.HistoryService
import org.cibseven.bpm.engine.OptimisticLockingException
import org.cibseven.bpm.engine.RuntimeService
import org.cibseven.bpm.engine.externaltask.ExternalTask
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.web.client.ResourceAccessException
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Route A: the worker holds the task for the whole verification and extends its lock. Drives the service through its
 * REST API with the real worker; the engine API is used to look at the external task and to play a second worker.
 */
@ServiceTest
class IdentityRouteTest {

    @Autowired private lateinit var api: IdentityVerificationApi
    @Autowired private lateinit var identService: ScriptedIdentService
    @Autowired private lateinit var repository: IdentityVerificationRepository
    @Autowired private lateinit var creditCheckApi: CreditCheckApi
    @Autowired private lateinit var creditAgency: ScriptedCreditAgency
    @Autowired private lateinit var runtimeService: RuntimeService
    @Autowired private lateinit var externalTaskService: ExternalTaskService
    @Autowired private lateinit var historyService: HistoryService
    @Autowired private lateinit var transactionManager: PlatformTransactionManager

    @Value("\${camunda.bpm.client.lock-duration}")
    private var lockDurationMillis: Long = 0

    @AfterEach
    fun resetDoubles() {
        identService.reset()
        creditAgency.reset()
    }

    @Test
    fun `the worker keeps the task through a verification three times as long as its lock and completes it once`() {
        val processInstanceId = api.startVerification("APP-ID-1")
        val firstLock = awaitLockedTask(processInstanceId)

        await atMost Duration.ofSeconds(5) untilAsserted {
            val task = externalTask(processInstanceId)
            assertThat(task?.workerId).isEqualTo(firstLock.workerId)
            assertThat(task?.lockExpirationTime).describedAs("the lock was extended").isAfter(firstLock.lockExpirationTime)
        }

        awaitEndedAt(processInstanceId, FlowNodes.EndEventIdentityChecked.ELEMENT_ID)
        assertThat(verificationTime(processInstanceId)).isGreaterThanOrEqualTo(Duration.ofMillis(3 * lockDurationMillis))
        assertThat(identService.requests).describedAs("verified exactly once").hasSize(1)
        assertThat(result(processInstanceId)).isEqualTo("VERIFIED")
        assertThat(repository.findById(identService.requests.single())?.result).describedAs("stored").isEqualTo(VERIFIED)
    }

    @Test
    fun `while a verification runs, the client goes on fetching the tasks of other topics`() {
        val verificationStarted = CountDownLatch(1)
        val verificationDone = CountDownLatch(1)
        identService.onVerify { _, _ ->
            verificationStarted.countDown()
            verificationDone.await()
            VERIFIED
        }

        val identityProcessId = api.startVerification("APP-ID-2")
        val creditCheckProcessId = try {
            assertThat(verificationStarted.await(10, TimeUnit.SECONDS)).isTrue()
            creditCheckApi.startCreditCheck("APP-WHILE-VERIFYING").also {
                await atMost Duration.ofSeconds(3) untilAsserted {
                    assertThat(creditAgency.requests).describedAs("the credit check went out").hasSize(1)
                }
            }
        } finally {
            verificationDone.countDown()
        }

        awaitEndedAt(identityProcessId, FlowNodes.EndEventIdentityChecked.ELEMENT_ID)
        runtimeService.deleteProcessInstance(creditCheckProcessId, "test done")
    }

    @Test
    fun `a worker that lost its lock to another worker does not complete the task`() {
        val verificationStarted = CountDownLatch(1)
        val verificationDone = CountDownLatch(1)
        identService.onVerify { _, _ ->
            verificationStarted.countDown()
            verificationDone.await()
            VERIFIED
        }
        val processInstanceId = api.startVerification("APP-ID-3")
        assertThat(verificationStarted.await(10, TimeUnit.SECONDS)).isTrue()

        takeOverLock(checkNotNull(externalTask(processInstanceId)).id)
        Thread.sleep(lockDurationMillis) // the next heartbeat finds the lock taken
        verificationDone.countDown()

        Awaitility.await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3)).untilAsserted {
            assertThat(externalTask(processInstanceId)?.workerId).describedAs("the task stays with the other worker")
                .isEqualTo(INTRUDER)
        }
        runtimeService.deleteProcessInstance(processInstanceId, "test done")
    }

    @Test
    fun `when the ident service cannot be reached the worker reports a failure and the engine retries later`() {
        identService.onVerify { _, _ -> throw ResourceAccessException("I/O error on POST request: Connection refused") }

        val processInstanceId = api.startVerification("APP-ID-4")

        await atMost Duration.ofSeconds(10) untilAsserted {
            val task = externalTask(processInstanceId)
            assertThat(task?.errorMessage).isEqualTo("The ident service did not verify the identity")
            assertThat(task?.retries).isEqualTo(2)
        }
        runtimeService.deleteProcessInstance(processInstanceId, "test done")
    }

    /**
     * Plays a second worker that gets the task. Unlock and lock share one transaction, so the real worker's client
     * cannot fetch the task in between; tried again when it meets a heartbeat of the real worker.
     */
    private fun takeOverLock(taskId: String) {
        Awaitility.await().atMost(Duration.ofSeconds(5)).ignoreExceptionsInstanceOf(OptimisticLockingException::class.java)
            .untilAsserted {
                TransactionTemplate(transactionManager).executeWithoutResult {
                    externalTaskService.unlock(taskId)
                    externalTaskService.lock(taskId, INTRUDER, Duration.ofMinutes(1).toMillis())
                }
            }
    }

    private fun externalTask(processInstanceId: String): ExternalTask? =
        externalTaskService.createExternalTaskQuery().processInstanceId(processInstanceId).singleResult()

    private fun awaitLockedTask(processInstanceId: String): ExternalTask =
        await atMost Duration.ofSeconds(10) untilNotNull {
            externalTask(processInstanceId)?.takeIf { it.workerId != null }
        }

    private fun awaitEndedAt(processInstanceId: String, endEventId: String) {
        await atMost Duration.ofSeconds(20) untilAsserted {
            val ended = historyService.createHistoricActivityInstanceQuery().processInstanceId(processInstanceId)
                .activityId(endEventId).finished().count()
            assertThat(ended).isOne()
        }
    }

    private fun verificationTime(processInstanceId: String): Duration {
        val verification = historyService.createHistoricActivityInstanceQuery().processInstanceId(processInstanceId)
            .activityId(FlowNodes.ServiceTaskVerifyIdentity.ELEMENT_ID).singleResult()
        return Duration.ofMillis(verification.durationInMillis)
    }

    private fun result(processInstanceId: String): Any? =
        historyService.createHistoricVariableInstanceQuery().processInstanceId(processInstanceId)
            .variableName(IdentityVariables.RESULT).singleResult()?.value

    private companion object {
        const val INTRUDER = "intruder"
    }
}
