package io.miragon.tasklist.contract.provider

import dev.bpmcrafters.processengineapi.Empty
import dev.bpmcrafters.processengineapi.task.CompleteTaskByErrorCmd
import dev.bpmcrafters.processengineapi.task.CompleteTaskCmd
import dev.bpmcrafters.processengineapi.task.UserTaskCompletionApi
import io.camunda.client.api.ProblemDetail
import io.camunda.client.api.command.ClientException
import io.camunda.client.api.command.MalformedResponseException
import io.camunda.client.api.command.ProblemException
import io.miragon.tasklist.contract.ValidationFailed
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.net.ConnectException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeoutException

class UserTasksTest {

    @Test
    fun `tells whether the task was still there`() {
        assertThat(completeThrough { CompletableFuture.completedFuture(Empty) }).isTrue()
        assertThat(completeThrough { throw problem(404, "no such user task", "NOT_FOUND") }).isFalse()
    }

    @Test
    fun `a denial names the listener's reason`() {
        assertThatThrownBy {
            completeThrough {
                throw problem(409, "Completion of the User Task with key '1' was denied by Task Listener. Reason to deny: 'Amount missing'")
            }
        }
            .isInstanceOf(ValidationFailed::class.java)
            .hasMessage("Amount missing")
    }

    @Test
    fun `any other failure stays Camunda's, because the task may be completed all the same`() {
        for (
            failure in listOf(
                problem(504, "request timed out between gateway and broker"),
                problem(409, "Command 'COMPLETE' rejected with code 'INVALID_STATE': it is in state 'COMPLETING'"),
                problem(500, "boom"),
                // Not Camunda's word on the task: a wrong path, or a proxy without a route to Camunda.
                problem(404, "No static resource", "Not Found"),
                MalformedResponseException("404 page not found", 404, "Not Found"),
                ClientException("timed out", TimeoutException()),
                ClientException("not sent", ConnectException()),
                NumberFormatException("For input string: \"x\""),
            )
        ) {
            assertThatThrownBy { completeThrough { throw failure } }.isSameAs(failure)
        }
    }

    /** The C8 adapter throws in the caller's thread; an adapter that sends the command later fails the future. */
    @Test
    fun `reads Camunda's answer from a failed future as well`() {
        val timeout = problem(504, "timed out")

        assertThat(completeThrough { CompletableFuture.failedFuture(problem(404, "no such user task", "NOT_FOUND")) }).isFalse()
        assertThatThrownBy { completeThrough { CompletableFuture.failedFuture(timeout) } }.isSameAs(timeout)
    }

    private fun completeThrough(answer: () -> CompletableFuture<Empty>) =
        object : UserTaskCompletionApi {
            override fun completeTask(cmd: CompleteTaskCmd) = answer()
            override fun completeTaskByError(cmd: CompleteTaskByErrorCmd) = throw UnsupportedOperationException()
        }.completeUserTask("1")

    private fun problem(status: Int, detail: String, title: String? = null) =
        ProblemException(status, "HTTP $status", ProblemDetail().setStatus(status).setTitle(title).setDetail(detail))
}
