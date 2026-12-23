package io.miragon.miravelo.creditcheck.adapter.outbound.creditagency

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * @property url the credit agency's API.
 * @property resultUrl where the agency delivers the result: the endpoint of this service.
 */
@ConfigurationProperties("credit-agency")
data class CreditAgencyProperties(val url: String, val resultUrl: String)
