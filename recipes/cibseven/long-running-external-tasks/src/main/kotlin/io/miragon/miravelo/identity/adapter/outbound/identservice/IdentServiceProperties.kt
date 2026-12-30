package io.miragon.miravelo.identity.adapter.outbound.identservice

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/**
 * @property url the ident service's API.
 * @property readTimeout how long one verification may take before the call fails.
 */
@ConfigurationProperties("ident-service")
data class IdentServiceProperties(val url: String, val readTimeout: Duration)
