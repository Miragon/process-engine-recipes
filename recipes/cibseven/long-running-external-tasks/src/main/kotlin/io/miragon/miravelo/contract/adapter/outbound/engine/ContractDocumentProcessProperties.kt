package io.miragon.miravelo.contract.adapter.outbound.engine

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/** @property documentTimeout how long a contract document may take before a person prepares the contract. */
@ConfigurationProperties("contract")
data class ContractDocumentProcessProperties(val documentTimeout: Duration)
