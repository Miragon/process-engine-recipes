package io.miragon.tasklist.payment

import dev.bpmcrafters.processengineapi.process.StartProcessApi
import dev.bpmcrafters.processengineapi.process.StartProcessByDefinitionCmd
import dev.bpmcrafters.processengineapi.process.StartProcessCommand
import dev.bpmcrafters.processengineapi.task.CompleteTaskCmd
import dev.bpmcrafters.processengineapi.task.UserTaskCompletionApi
import io.camunda.client.CamundaClient
import io.camunda.client.api.ProblemDetail
import io.camunda.client.api.command.ProblemException
import io.camunda.client.api.search.response.UserTask
import io.camunda.process.test.api.CamundaAssert.assertThatProcessInstance
import io.camunda.process.test.api.CamundaAssert.assertThatUserTask
import io.camunda.process.test.api.CamundaProcessTestContext
import io.camunda.process.test.api.CamundaSpringProcessTest
import io.camunda.process.test.api.assertions.ProcessInstanceSelectors.byKey
import io.camunda.process.test.api.assertions.UserTaskSelectors.byProcessInstanceKey
import io.miragon.tasklist.contract.TaskContext
import io.miragon.tasklist.contract.TaskState
import io.miragon.tasklist.contract.TaskSubmission
import io.miragon.tasklist.contract.UserContext
import io.miragon.tasklist.payment.check.PaymentDecisions
import io.miragon.tasklist.payment.process.PaymentProcessProcessApi.FlowNodes
import org.assertj.core.api.Assertions.assertThat
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.after
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.stubbing.Stubber
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.transaction.support.TransactionTemplate
import java.math.BigDecimal
import java.time.Duration

/**
 * Runs the application against Camunda (Camunda Process Test, one container for the class) and PostgreSQL.
 * A fake order application receives the payment results. The task manager is not part of this test:
 * the test calls the provider API itself, with a task context built from the user task in Camunda.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = [
        "payment.callback.allowed-hosts=localhost",
        "payment.callback.retry-backoff=1s",
        "camunda.process-test.camunda-env-vars[CAMUNDA_PROCESSINSTANCECREATION_BUSINESSIDUNIQUENESSENABLED]=true",
    ],
)
@CamundaSpringProcessTest
@Import(PostgresContainer::class, FakeOrderApplication::class)
class PaymentProcessTest {

    @Autowired
    private lateinit var camunda: CamundaClient

    @Autowired
    private lateinit var processTest: CamundaProcessTestContext

    @Autowired
    private lateinit var orderApplication: FakeOrderApplication

    @Autowired
    private lateinit var payments: PaymentRepository

    @Autowired
    private lateinit var jdbc: JdbcClient

    @Autowired
    private lateinit var decisions: PaymentDecisions

    @Autowired
    private lateinit var transactions: TransactionTemplate

    @MockitoSpyBean
    private lateinit var processes: StartProcessApi

    @MockitoSpyBean
    private lateinit var userTasks: UserTaskCompletionApi

    @LocalServerPort
    private var port = 0

    private val http by lazy { RestTestClient.bindToServer().baseUrl("http://localhost:$port").build() }

    private val received = mapOf("paymentReceived" to true, "amountReceived" to 129.90)

    /** Every test starts with an empty Camunda, so a command left over from the last one would have no process. */
    @BeforeEach
    fun forgetEarlierPayments() {
        jdbc.sql("DELETE FROM outbox_record").update()
        jdbc.sql("DELETE FROM payments").update()
        orderApplication.reset()
    }

    @Test
    fun `requests a payment once per order`() {
        val paymentId = requestPayment("ORD-1001")
            .expectStatus().isCreated()
            .expectHeader().valueMatches(HttpHeaders.LOCATION, "/api/v1/payments/PAY-\\d+")
            .returnResult(Map::class.java).responseBody!!["paymentId"] as String

        requestPayment("ORD-1001")
            .expectStatus().isOk()
            .expectBody().jsonPath("$.paymentId").isEqualTo(paymentId)
        requestPayment("ORD-1001", amount = "99.00")
            .expectStatus().isEqualTo(409)
            .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .expectBody().jsonPath("$.paymentId").isEqualTo(paymentId)

        http.get().uri("/api/v1/payments/{id}", paymentId).exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.orderId").isEqualTo("ORD-1001")
            .jsonPath("$.amount").isEqualTo(129.90)
            .jsonPath("$.status").isEqualTo("OPEN")
    }

    @Test
    fun `refuses what it cannot serve and stores nothing`() {
        requestPayment("ORD-1002", callbackUrl = "http://payment-db:5432/")
            .expectStatus().isBadRequest()
            .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .expectBody().jsonPath("$.errors[0].field").isEqualTo("callbackUrl")
        http.post().uri("/api/v1/payments").contentType(MediaType.APPLICATION_JSON).body("""{"orderId": "ORD-1002"}""").exchange()
            .expectStatus().isBadRequest()
            .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
        http.get().uri("/api/v1/payments/PAY-1").exchange()
            .expectStatus().isNotFound()
            .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)

        assertThat(payments.findByOrderId("ORD-1002")).isNull()
    }

    @Test
    fun `opens the check payment task for the finance team`() {
        val payment = createPayment()

        assertThatProcessInstance(byKey(payment.processInstanceKey))
            .isActive()
            .hasActiveElements(FlowNodes.UserTaskCheckPayment.ELEMENT_ID)
            .hasVariable("subject", "Payment ${payment.id} · Order ORD-1001 · 129.90 EUR")
        assertThatUserTask(byProcessInstanceKey(payment.processInstanceKey)).isCreated().hasCandidateGroup("finance")
        val task = checkPaymentTask(payment)
        assertThat(task.customHeaders).containsEntry("domain", "payment")
        assertThat(task.externalFormReference).isEqualTo("check-payment@1")
        assertThat(task.businessId).isEqualTo(payment.id)
        val variables = camunda.newVariableSearchRequest().filter { it.processInstanceKey(payment.processInstanceKey) }.send().join().items()
        assertThat(variables.map { it.name }).describedAs("the business key is no variable").doesNotContain("businessKey")

        openForm(task, assignee = "anna")
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.type").isEqualTo("json-forms")
            .jsonPath("$.formRef").isEqualTo("check-payment@1")
            .jsonPath("$.readOnly").isEqualTo(false)
            .jsonPath("$.data.invoiceAmount").isEqualTo("129.90 EUR")
            .jsonPath("$.schema.required[0]").isEqualTo("paymentReceived")
        openForm(task, assignee = null)
            .expectStatus().isOk()
            .expectBody().jsonPath("$.readOnly").isEqualTo(true)
    }

    @Test
    fun `reports a received payment to the order application`() {
        val payment = createPayment()

        completeTask(checkPaymentTask(payment), received).expectStatus().isAccepted()

        assertThatProcessInstance(byKey(payment.processInstanceKey))
            .isCompleted()
            .hasCompletedElements(
                FlowNodes.UserTaskCheckPayment.ELEMENT_ID,
                FlowNodes.ServiceTaskReportPaymentResult.ELEMENT_ID,
                FlowNodes.EndEventPaymentChecked.ELEMENT_ID,
            )
            .hasVariable("paymentStatus", "PAID")
        assertThat(orderApplication.results).containsExactly(
            mapOf("orderId" to "ORD-1001", "paymentId" to payment.id, "status" to "PAID", "reason" to null),
        )
        val paid = payments.find(payment.id)!!
        assertThat(paid.status).isEqualTo(PaymentStatus.PAID)
        assertThat(paid.amountReceived).isEqualByComparingTo("129.90")
        assertThat(paid.reportedAt).isNotNull()
    }

    @Test
    fun `refuses a rejection without a reason and keeps the task open`() {
        val payment = createPayment()
        val task = checkPaymentTask(payment)

        completeTask(task, mapOf("paymentReceived" to false))
            .expectStatus().isEqualTo(422)
            .expectBody()
            .jsonPath("$.code").isEqualTo("VALIDATION_FAILED")
            .jsonPath("$.errors[0].field").isEqualTo("rejectionReason")
        completeTask(task, mapOf("paymentReceived" to true, "amountReceived" to 120))
            .expectStatus().isEqualTo(422)
            .expectBody()
            .jsonPath("$.errors[0].message").isEqualTo("The received amount must match the invoice amount of 129.90 EUR")

        assertThatProcessInstance(byKey(payment.processInstanceKey)).isActive().hasActiveElements(FlowNodes.UserTaskCheckPayment.ELEMENT_ID)
        assertThat(payments.find(payment.id)!!.status).isEqualTo(PaymentStatus.OPEN)
    }

    @Test
    fun `reminds the customer and keeps the task open`() {
        val payment = createPayment()
        checkPaymentTask(payment)

        processTest.increaseTime(Duration.ofDays(3))

        assertThatProcessInstance(byKey(payment.processInstanceKey))
            .isActive()
            .hasCompletedElements(FlowNodes.ServiceTaskSendPaymentReminder.ELEMENT_ID, FlowNodes.EndEventReminderSent.ELEMENT_ID)
            .hasActiveElements(FlowNodes.UserTaskCheckPayment.ELEMENT_ID)
        assertThat(payments.find(payment.id)!!.remindersSent).isEqualTo(1)
    }

    @Test
    fun `rejects an overdue payment and reports it`() {
        val payment = createPayment()
        checkPaymentTask(payment)

        processTest.increaseTime(Duration.ofDays(14))

        assertThatProcessInstance(byKey(payment.processInstanceKey))
            .isCompleted()
            .hasTerminatedElements(FlowNodes.UserTaskCheckPayment.ELEMENT_ID)
            .hasCompletedElements(
                FlowNodes.ServiceTaskMarkPaymentOverdue.ELEMENT_ID,
                FlowNodes.ServiceTaskReportOverdueResult.ELEMENT_ID,
                FlowNodes.EndEventPaymentOverdue.ELEMENT_ID,
            )
        assertThatUserTask(byProcessInstanceKey(payment.processInstanceKey)).isCanceled()
        assertThat(orderApplication.results).containsExactly(
            mapOf("orderId" to "ORD-1001", "paymentId" to payment.id, "status" to "REJECTED", "reason" to "Payment overdue"),
        )
        assertThat(payments.find(payment.id)!!.status).isEqualTo(PaymentStatus.REJECTED)
    }

    @Test
    fun `retries a result the order application cannot take yet`() {
        orderApplication.answerNext(HttpStatus.SERVICE_UNAVAILABLE)
        val payment = createPayment()

        completeTask(checkPaymentTask(payment), received).expectStatus().isAccepted()

        assertThatProcessInstance(byKey(payment.processInstanceKey)).isCompleted().hasNoActiveIncidents()
        assertThat(orderApplication.results).hasSize(2)
    }

    @Test
    fun `raises an incident when the order application refuses the result`() {
        orderApplication.answerNext(HttpStatus.CONFLICT)
        val payment = createPayment()

        completeTask(checkPaymentTask(payment), received).expectStatus().isAccepted()

        assertThatProcessInstance(byKey(payment.processInstanceKey)).isActive().hasActiveIncidents()
        val incident = camunda.newIncidentSearchRequest()
            .filter { it.processInstanceKey(payment.processInstanceKey) }
            .send().join().items().single()
        assertThat(incident.errorMessage).startsWith("The order application answered 409")
        assertThat(orderApplication.results).hasSize(1)
    }

    @Test
    fun `tells Camunda nothing about a decision that is not committed`() {
        val payment = createPayment()
        val task = checkPaymentTask(payment)

        transactions.executeWithoutResult {
            decisions.record(task.userTaskKey.toString(), payment, PaymentDecision.paid(BigDecimal("129.90")))
            it.setRollbackOnly()
        }

        // The outbox looks for new commands every 200 ms.
        verify(userTasks, after(1000).never()).completeTask(anyCompletion())
        assertThat(payments.find(payment.id)!!.status).isEqualTo(PaymentStatus.OPEN)
        completeTask(task, received).expectStatus().isAccepted()
        assertThatProcessInstance(byKey(payment.processInstanceKey)).isCompleted()
    }

    @Test
    fun `finishes a payment on its own when a request to Camunda and an answer get lost`() {
        losingARequestAndAnAnswer().`when`(processes).startProcess(anyStart())
        losingARequestAndAnAnswer().`when`(userTasks).completeTask(anyCompletion())
        val payment = createPayment()

        completeTask(checkPaymentTask(payment), received).expectStatus().isAccepted()

        assertThatProcessInstance(byKey(payment.processInstanceKey)).isCompleted().hasVariable("paymentStatus", "PAID")
        await().atMost(Duration.ofSeconds(30)).until { outbox().isEmpty() }
        verify(processes, times(3)).startProcess(anyStart())
        verify(userTasks, times(3)).completeTask(anyCompletion())
        assertThat(processInstancesOf(payment)).hasSize(1)
        assertThat(orderApplication.results).hasSize(1)
    }

    @Test
    fun `gives up on a completion that a listener denies until a person sends it again`() {
        val denial = ProblemDetail().setStatus(409).setDetail("Completion of the User Task was denied by Task Listener. Reason to deny: 'Amount missing'")
        doThrow(ProblemException(409, "Conflict", denial)).doCallRealMethod().`when`(userTasks).completeTask(anyCompletion())
        val payment = createPayment()

        completeTask(checkPaymentTask(payment), received).expectStatus().isAccepted()

        await().atMost(Duration.ofSeconds(30)).until { outbox() == listOf("FAILED") }
        verify(userTasks, times(1)).completeTask(anyCompletion())
        assertThatProcessInstance(byKey(payment.processInstanceKey)).isActive().hasActiveElements(FlowNodes.UserTaskCheckPayment.ELEMENT_ID)

        // The statement of docs/architecture.md.
        jdbc.sql("UPDATE outbox_record SET status = 'NEW', failure_count = 0, next_retry_at = now() WHERE status = 'FAILED' AND record_key = :paymentId")
            .param("paymentId", payment.id)
            .update()

        assertThatProcessInstance(byKey(payment.processInstanceKey)).isCompleted()
    }

    private fun requestPayment(orderId: String, amount: String = "129.90", callbackUrl: String = callbackUrl(orderId)) =
        http.post().uri("/api/v1/payments")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {"orderId": "$orderId", "amount": $amount, "currency": "EUR",
                 "customer": {"name": "Alice Smith", "email": "alice@example.com"}, "callbackUrl": "$callbackUrl"}
                """,
            )
            .exchange()

    private fun callbackUrl(orderId: String) = "http://localhost:$port/fake-order-app/api/v1/orders/$orderId/payment-result"

    /** The first command does not reach Camunda. Camunda carries out the second, but its answer gets lost. */
    private fun losingARequestAndAnAnswer(): Stubber =
        doThrow(IllegalStateException("Camunda is not available"))
            .doAnswer { it.callRealMethod(); throw IllegalStateException("The answer got lost.") }
            .doCallRealMethod()

    // Mockito's matcher returns null, which a Kotlin parameter refuses; the matcher still counts, not the stand-in.
    private fun anyStart(): StartProcessCommand = any(StartProcessCommand::class.java) ?: StartProcessByDefinitionCmd("")

    private fun anyCompletion(): CompleteTaskCmd = any(CompleteTaskCmd::class.java) ?: CompleteTaskCmd("")

    /** The status of every command that waits in the outbox. */
    private fun outbox(): List<String> = jdbc.sql("SELECT status FROM outbox_record").query { row, _ -> row.getString("status") }.list()

    /** The process of the payment, once it has started. */
    private val Payment.processInstanceKey: Long
        get() = await().atMost(Duration.ofSeconds(30)).until({ processInstancesOf(this) }) { it.isNotEmpty() }.first()

    private fun processInstancesOf(payment: Payment): List<Long> =
        camunda.newProcessInstanceSearchRequest().filter { it.businessId(payment.id) }.send().join().items().map { it.processInstanceKey }

    private fun createPayment(orderId: String = "ORD-1001"): Payment {
        requestPayment(orderId).expectStatus().isCreated()
        return payments.findByOrderId(orderId)!!
    }

    private fun checkPaymentTask(payment: Payment): UserTask {
        assertThatUserTask(byProcessInstanceKey(payment.processInstanceKey)).isCreated()
        return camunda.newUserTaskSearchRequest()
            .filter { it.processInstanceKey(payment.processInstanceKey).elementId(FlowNodes.UserTaskCheckPayment.ELEMENT_ID) }
            .send().join().items().single()
    }

    private fun openForm(task: UserTask, assignee: String?) =
        http.post().uri("/tasklist/v1/tasks/{key}/form", task.userTaskKey)
            .header(HttpHeaders.AUTHORIZATION, "Bearer payment-demo-token")
            .contentType(MediaType.APPLICATION_JSON)
            .body(taskContext(task, assignee))
            .exchange()

    private fun completeTask(task: UserTask, data: Map<String, Any?>) =
        http.post().uri("/tasklist/v1/tasks/{key}/completion", task.userTaskKey)
            .header(HttpHeaders.AUTHORIZATION, "Bearer payment-demo-token")
            .contentType(MediaType.APPLICATION_JSON)
            .body(TaskSubmission(taskContext(task, assignee = "anna"), data))
            .exchange()

    /** What the task manager would send: the task as Camunda knows it, claimed by Anna from finance. */
    private fun taskContext(task: UserTask, assignee: String?) = TaskContext(
        userTaskKey = task.userTaskKey.toString(),
        processInstanceKey = task.processInstanceKey.toString(),
        processDefinitionKey = task.processDefinitionKey.toString(),
        processDefinitionId = task.bpmnProcessId,
        processDefinitionVersion = task.processDefinitionVersion,
        elementId = task.elementId,
        formRef = task.externalFormReference,
        businessId = task.businessId,
        state = TaskState.OPEN,
        assignee = assignee,
        candidateGroups = task.candidateGroups,
        tenantId = task.tenantId,
        user = UserContext("anna", listOf("finance")),
    )
}
