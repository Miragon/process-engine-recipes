package io.miragon.miravelo.simulatedsystems.creditagency

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/** @property replyDelay how long the agency works on a request before it delivers the result. */
@ConfigurationProperties("simulated.credit-agency")
data class SimulatedCreditAgencyProperties(val replyDelay: Duration)
