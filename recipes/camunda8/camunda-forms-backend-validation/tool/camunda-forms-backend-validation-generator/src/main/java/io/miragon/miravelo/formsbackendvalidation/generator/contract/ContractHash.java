package io.miragon.miravelo.formsbackendvalidation.generator.contract;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import io.miragon.miravelo.formsbackendvalidation.generator.FormContractException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * The hash of a form contract: SHA-256 over its canonical JSON. Only what callers depend on goes in, so a new label,
 * text or layout keeps the hash; a new key, type, required flag, read-only flag or option value changes it.
 */
public final class ContractHash {

    private static final String ALGORITHM = "SHA-256";
    private static final String PREFIX = "sha256:";
    private static final ObjectMapper CANONICAL_JSON =
            new ObjectMapper().enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);

    private ContractHash() {}

    public static String of(final FormContract contract) {
        try {
            final byte[] canonical = CANONICAL_JSON.writeValueAsString(contract).getBytes(StandardCharsets.UTF_8);
            return PREFIX
                    + HexFormat.of()
                            .formatHex(MessageDigest.getInstance(ALGORITHM).digest(canonical));
        } catch (final JsonProcessingException | NoSuchAlgorithmException e) {
            throw new FormContractException("Cannot hash the contract of " + contract.formId(), e);
        }
    }
}
