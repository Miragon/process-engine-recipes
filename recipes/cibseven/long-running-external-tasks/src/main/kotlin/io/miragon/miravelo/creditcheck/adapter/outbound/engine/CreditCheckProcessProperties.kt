package io.miragon.miravelo.creditcheck.adapter.outbound.engine

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/** @property replyTimeout how long a credit check waits for the agency's result before it ends as timed out. */
@ConfigurationProperties("credit-check")
data class CreditCheckProcessProperties(val replyTimeout: Duration)
