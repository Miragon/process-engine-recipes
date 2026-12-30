package io.miragon.miravelo.contract.adapter.inbound.cibseven

import org.springframework.boot.context.properties.ConfigurationProperties

/** @property workerThreads how many contract documents are rendered at the same time. */
@ConfigurationProperties("contract")
data class ContractWorkerProperties(val workerThreads: Int)
