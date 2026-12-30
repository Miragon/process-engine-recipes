package io.miragon.miravelo.leasing.domain;

/** How long the employee leases the bike. Which terms are offered is a rule of the form, not of this type. */
public record LeaseTerm(int months) {

    public LeaseTerm {
        if (months <= 0) {
            throw new IllegalArgumentException("A lease term must be at least one month, found " + months);
        }
    }
}
