package io.miragon.miravelo.leasing.domain;

/** The key the engine gives a user task; 64 bits, so the API sends it as a string. */
public record TaskKey(long value) {

    @Override
    public String toString() {
        return String.valueOf(value);
    }
}
