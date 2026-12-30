package io.miragon.miravelo.contract.adapter.outbound.renderer

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/** @property renderingTime how long rendering one contract takes. */
@ConfigurationProperties("contract-renderer")
data class ContractRendererProperties(val renderingTime: Duration)
