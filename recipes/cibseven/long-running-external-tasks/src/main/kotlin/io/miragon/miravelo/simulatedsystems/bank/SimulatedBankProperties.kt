package io.miragon.miravelo.simulatedsystems.bank

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/** @property verificationTime how long verifying one account takes. */
@ConfigurationProperties("simulated.bank")
data class SimulatedBankProperties(val verificationTime: Duration)
