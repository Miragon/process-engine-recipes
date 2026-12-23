package io.miragon.tasklist.payment.engine.camunda

import dev.bpmcrafters.processengineapi.CommonRestrictions
import dev.bpmcrafters.processengineapi.MetaInfo
import dev.bpmcrafters.processengineapi.MetaInfoAware
import dev.bpmcrafters.processengineapi.process.ProcessInformation
import dev.bpmcrafters.processengineapi.process.StartProcessApi
import dev.bpmcrafters.processengineapi.process.StartProcessByDefinitionCmd
import dev.bpmcrafters.processengineapi.process.StartProcessCommand
import io.camunda.client.CamundaClient
import io.camunda.client.api.command.ProblemException
import io.miragon.tasklist.payment.engine.ProcessAlreadyStarted
import java.util.concurrent.CompletableFuture

/**
 * Starts the latest version of a process like the C8 adapter does, and sets Camunda's business ID from the business key
 * in the payload, which the adapter 2026.11.1 drops. It runs in the caller's thread and throws Camunda's exception.
 *
 * A second start with the business ID of an active instance throws [ProcessAlreadyStarted]. That takes a cluster that
 * keeps business IDs unique (`camunda.process-instance-creation.business-id-uniqueness-enabled`); any other cluster
 * starts a second instance.
 */
class C8StartProcessApi(private val camunda: CamundaClient) : StartProcessApi {

    override fun startProcess(cmd: StartProcessCommand): CompletableFuture<ProcessInformation> {
        require(cmd is StartProcessByDefinitionCmd) { "Only a start by definition is supported, not ${cmd.javaClass.simpleName}." }
        ensureSupported(cmd.restrictions)
        val payload = cmd.get()
        val businessKey = payload[CommonRestrictions.BUSINESS_KEY] as String?
        val instance = try {
            camunda.newCreateInstanceCommand()
                .bpmnProcessId(cmd.definitionKey)
                .latestVersion()
                .variables(payload - CommonRestrictions.BUSINESS_KEY)
                .apply { if (businessKey != null) businessId(businessKey) }
                .send().join()
        } catch (e: ProblemException) {
            throw if (businessKey != null && e.details()?.title == "ALREADY_EXISTS") ProcessAlreadyStarted(businessKey) else e
        }
        return CompletableFuture.completedFuture(
            ProcessInformation(
                instance.processInstanceKey.toString(),
                mapOf(
                    CommonRestrictions.PROCESS_DEFINITION_KEY to instance.bpmnProcessId,
                    CommonRestrictions.PROCESS_DEFINITION_ID to instance.processDefinitionKey.toString(),
                    CommonRestrictions.TENANT_ID to instance.tenantId,
                ),
            ),
        )
    }

    override fun getSupportedRestrictions(): Set<String> = emptySet()

    override fun meta(instance: MetaInfoAware): MetaInfo = throw UnsupportedOperationException("The recipe reads no meta information.")
}
