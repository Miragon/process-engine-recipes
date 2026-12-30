package io.miragon.miravelo.leasing.domain;

import java.math.BigDecimal;
import java.util.Objects;

/** What the employee pays per month, in euros. Its limits are rules of the form, not of this type. */
public record MonthlyRate(BigDecimal amount) {

    public MonthlyRate {
        Objects.requireNonNull(amount, "amount");
        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("A monthly rate must be more than zero, found " + amount);
        }
    }
}
