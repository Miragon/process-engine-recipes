package io.miragon.miravelo.payment.adapter.inbound.cibseven

import org.springframework.boot.context.properties.ConfigurationProperties

/** @property workerThreads how many accounts this instance verifies at the same time. */
@ConfigurationProperties("payment")
data class PaymentWorkerProperties(val workerThreads: Int)
