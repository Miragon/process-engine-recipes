package io.miragon.tasklist.payment.api

import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler

/** Answers every error of the payments API as `application/problem+json`, including malformed requests. */
@RestControllerAdvice(assignableTypes = [PaymentController::class])
class PaymentApiExceptionHandler : ResponseEntityExceptionHandler()
