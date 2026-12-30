package io.miragon.miravelo.simulatedsystems.identservice

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/** @property verificationTime how long checking one ID document and selfie takes. */
@ConfigurationProperties("simulated.ident-service")
data class SimulatedIdentServiceProperties(val verificationTime: Duration)
