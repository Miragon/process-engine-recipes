package io.miragon.miravelo

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.cibseven.bpm.engine.BadUserRequestException
import org.cibseven.bpm.engine.ExternalTaskService
import org.cibseven.bpm.engine.RepositoryService
import org.cibseven.bpm.engine.RuntimeService
import org.cibseven.bpm.engine.exception.NotFoundException
import org.cibseven.bpm.engine.externaltask.LockedExternalTask
import org.cibseven.bpm.engine.impl.util.ClockUtil
import org.cibseven.bpm.model.bpmn.Bpmn
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.time.Duration
import java.util.UUID

/**
 * Why a worker should not hold its task for the whole work: what the engine does when a lock runs out. Two workers
 * fetch a task of a process no worker of the service subscribes to, and the engine clock stands in for the work.
 */
@ServiceTest
class ExternalTaskLockTest {

    @Autowired private lateinit var repositoryService: RepositoryService
    @Autowired private lateinit var runtimeService: RuntimeService
    @Autowired private lateinit var externalTaskService: ExternalTaskService

    private lateinit var businessKey: String

    @BeforeEach
    fun startProcessWithExternalTask() {
        val holdTheLock = Bpmn.createExecutableProcess(PROCESS_ID).camundaHistoryTimeToLive(1)
            .startEvent().serviceTask().camundaExternalTask(TOPIC).endEvent().done()
        repositoryService.createDeployment().name(PROCESS_ID).enableDuplicateFiltering(true)
            .addModelInstance("$PROCESS_ID.bpmn", holdTheLock).deploy()
        businessKey = UUID.randomUUID().toString()
        runtimeService.startProcessInstanceByKey(PROCESS_ID, businessKey)
    }

    @AfterEach
    fun resetClock() {
        ClockUtil.reset()
    }

    @Test
    fun `a task held longer than its lock goes to the next worker, and the first one can no longer complete it`() {
        val taskOfWorkerA = fetch("worker-a").single()

        ClockUtil.offset(LOCK.plusSeconds(1).toMillis()) // worker A still works
        val taskOfWorkerB = fetch("worker-b").single()

        assertThat(taskOfWorkerB.id).describedAs("the same work, a second time").isEqualTo(taskOfWorkerA.id)
        assertThatThrownBy { externalTaskService.complete(taskOfWorkerA.id, "worker-a") }
            .isInstanceOf(BadUserRequestException::class.java)
            .hasMessageContaining("locked by worker 'worker-b'")
    }

    @Test
    fun `replicas that share a worker id both get the task, and the engine cannot tell them apart`() {
        val taskOfReplicaOne = fetch("worker").single()

        ClockUtil.offset(LOCK.plusSeconds(1).toMillis())
        val taskOfReplicaTwo = fetch("worker").single()
        externalTaskService.complete(taskOfReplicaTwo.id, "worker")

        assertThat(taskOfReplicaTwo.id).isEqualTo(taskOfReplicaOne.id)
        assertThatThrownBy { externalTaskService.complete(taskOfReplicaOne.id, "worker") }
            .isInstanceOf(NotFoundException::class.java)
    }

    @Test
    fun `a worker that extends its lock in time keeps the task`() {
        val taskOfWorkerA = fetch("worker-a").single()

        ClockUtil.offset(LOCK.minusSeconds(5).toMillis())
        externalTaskService.extendLock(taskOfWorkerA.id, "worker-a", LOCK.toMillis())
        ClockUtil.offset(LOCK.plusSeconds(1).toMillis())

        assertThat(fetch("worker-b")).isEmpty()
        externalTaskService.complete(taskOfWorkerA.id, "worker-a")
    }

    private fun fetch(workerId: String): List<LockedExternalTask> =
        externalTaskService.fetchAndLock(1, workerId).topic(TOPIC, LOCK.toMillis()).businessKey(businessKey).execute()

    private companion object {
        const val PROCESS_ID = "holdTheLock"
        const val TOPIC = "lockDemo.holdTheLock"
        val LOCK: Duration = Duration.ofSeconds(20)
    }
}
