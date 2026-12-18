package io.miragon.miravelo.payment.adapter.outbound.bank

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/**
 * @property url the bank's API.
 * @property readTimeout how long one verification may take before the call fails.
 */
@ConfigurationProperties("bank")
data class BankProperties(val url: String, val readTimeout: Duration)
