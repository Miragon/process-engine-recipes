package io.miragon.miravelo.identity.adapter.inbound.cibseven

import org.springframework.boot.context.properties.ConfigurationProperties

/** @property workerThreads how many identities this instance verifies at the same time. */
@ConfigurationProperties("identity")
data class IdentityWorkerProperties(val workerThreads: Int)
