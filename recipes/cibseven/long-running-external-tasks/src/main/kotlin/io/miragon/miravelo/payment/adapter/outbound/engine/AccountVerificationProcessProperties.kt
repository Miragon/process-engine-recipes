package io.miragon.miravelo.payment.adapter.outbound.engine

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/** @property verificationTimeout how long an account verification waits for its result before it needs a person. */
@ConfigurationProperties("payment")
data class AccountVerificationProcessProperties(val verificationTimeout: Duration)
