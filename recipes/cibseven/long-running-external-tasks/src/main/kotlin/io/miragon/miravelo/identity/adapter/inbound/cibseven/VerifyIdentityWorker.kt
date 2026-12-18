package io.miragon.miravelo.identity.adapter.inbound.cibseven

import io.miragon.miravelo.identity.adapter.process.IdentityVariables
import io.miragon.miravelo.identity.adapter.process.ServiceTasks
import io.miragon.miravelo.identity.application.port.inbound.VerifyIdentityUseCase
import io.miragon.miravelo.identity.domain.ApplicationId
import io.miragon.miravelo.identity.domain.IdentityVerificationRequestId
import io.miragon.miravelo.identity.domain.IdentityVerificationResult
import org.cibseven.bpm.client.exception.BadRequestException
import org.cibseven.bpm.client.exception.ExternalTaskClientException
import org.cibseven.bpm.client.exception.NotFoundException
import org.cibseven.bpm.client.spring.annotation.ExternalTaskSubscription
import org.cibseven.bpm.client.task.ExternalTask
import org.cibseven.bpm.client.task.ExternalTaskHandler
import org.cibseven.bpm.client.task.ExternalTaskService
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.DisposableBean
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.time.Duration
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Holds the task for the whole verification, which takes longer than the lock:
 *
 * 1. [execute] starts extending the task's lock and hands the verification to a thread of its own, then returns.
 *    The client calls every handler one after the other in a single thread; blocking it for minutes would stop all
 *    other topics.
 * 2. While the verification runs, the lock is extended every half lock duration.
 * 3. When the verification is done, the lock is no longer extended, and the task is completed or failed, but only
 *    if this worker still holds the lock. Otherwise another worker owns the task now and does the work again.
 */
@Component
@ExternalTaskSubscription(topicName = ServiceTasks.IDENTITY_VERIFY_IDENTITY)
class VerifyIdentityWorker(
    private val useCase: VerifyIdentityUseCase,
    properties: IdentityWorkerProperties,
    @Value("\${camunda.bpm.client.lock-duration}") lockDurationMillis: Long,
) : ExternalTaskHandler, DisposableBean {

    private val log = LoggerFactory.getLogger(javaClass)
    private val lockDuration = Duration.ofMillis(lockDurationMillis)
    private val verificationThreads = Executors.newFixedThreadPool(properties.workerThreads)
    private val lockExtensionThread = Executors.newSingleThreadScheduledExecutor()

    override fun execute(externalTask: ExternalTask, externalTaskService: ExternalTaskService) {
        val lock = ExtendedLock(externalTask, externalTaskService)
        verificationThreads.execute { verifyAndReport(externalTask, externalTaskService, lock) }
    }

    private fun verifyAndReport(externalTask: ExternalTask, externalTaskService: ExternalTaskService, lock: ExtendedLock) {
        val verification = try {
            Result.success(useCase.verifyIdentity(ApplicationId(externalTask.businessKey), IdentityVerificationRequestId(externalTask.id)))
        } catch (failure: RuntimeException) {
            Result.failure(failure)
        }
        val stillHoldsLock = lock.stopExtending()
        if (!stillHoldsLock) {
            log.warn("Lost the lock of task {}, drops its verification", externalTask.id)
            return
        }
        verification
            .onSuccess { result -> complete(externalTask, externalTaskService, result) }
            .onFailure { failure -> reportFailure(externalTask, externalTaskService, failure) }
    }

    private fun complete(externalTask: ExternalTask, externalTaskService: ExternalTaskService, result: IdentityVerificationResult) {
        try {
            externalTaskService.complete(externalTask, mapOf(IdentityVariables.RESULT to result.name))
        } catch (refused: ExternalTaskClientException) {
            log.warn("Could not complete task {} with result {}: {}", externalTask.id, result, refused.message)
        }
    }

    private fun reportFailure(externalTask: ExternalTask, externalTaskService: ExternalTaskService, failure: Throwable) {
        val retriesLeft = (externalTask.retries ?: ATTEMPTS) - 1
        try {
            externalTaskService.handleFailure(
                externalTask,
                "The ident service did not verify the identity",
                failure.stackTraceToString(),
                retriesLeft,
                RETRY_DELAY.toMillis(),
            )
        } catch (refused: ExternalTaskClientException) {
            log.warn("Could not report the failure of task {}: {}", externalTask.id, refused.message)
        }
    }

    override fun destroy() {
        verificationThreads.shutdownNow()
        lockExtensionThread.shutdownNow()
    }

    /** Extends the lock of one task every half lock duration, from its creation until [stopExtending]. */
    private inner class ExtendedLock(
        private val externalTask: ExternalTask,
        private val externalTaskService: ExternalTaskService,
    ) {
        @Volatile
        private var lost = false

        private val extensions = lockDuration.dividedBy(2).toMillis().let { interval ->
            lockExtensionThread.scheduleAtFixedRate(::extend, interval, interval, TimeUnit.MILLISECONDS)
        }

        /** Returns true while this worker still holds the lock and may complete or fail the task. */
        fun stopExtending(): Boolean {
            extensions.cancel(false)
            return !lost
        }

        private fun extend() {
            try {
                externalTaskService.extendLock(externalTask, lockDuration.toMillis())
            } catch (refused: BadRequestException) {
                loseLock(refused) // another worker holds the task now
            } catch (gone: NotFoundException) {
                loseLock(gone) // the task was completed or cancelled meanwhile
            } catch (unreachable: ExternalTaskClientException) {
                // The engine did not answer: the lock still runs for half a lock duration, the next extension tries again.
                log.warn("Could not extend the lock of task {}, tries again: {}", externalTask.id, unreachable.message)
            }
        }

        private fun loseLock(refusal: ExternalTaskClientException) {
            lost = true
            extensions.cancel(false)
            log.warn("Lost the lock of task {}: {}", externalTask.id, refusal.message)
        }
    }

    companion object {
        /** After the last failed attempt the engine raises an incident on the task. */
        const val ATTEMPTS = 3
        val RETRY_DELAY: Duration = Duration.ofSeconds(10)
    }
}
