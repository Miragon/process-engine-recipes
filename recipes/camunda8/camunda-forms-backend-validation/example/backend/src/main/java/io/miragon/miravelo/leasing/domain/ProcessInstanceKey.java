package io.miragon.miravelo.leasing.domain;

/** The key the engine gives a process instance; 64 bits, so the API sends it as a string. */
public record ProcessInstanceKey(long value) {

    @Override
    public String toString() {
        return String.valueOf(value);
    }
}
