package io.miragon.miravelo.formsbackendvalidation.generator.contract;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import io.miragon.miravelo.formsbackendvalidation.generator.FormContractException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * The lock file: one contract hash per form id, sorted, so that a changed contract shows up as one changed line in
 * review.
 */
public final class ContractLock {

    private static final ObjectMapper JSON = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    private ContractLock() {}

    /** The current hashes of the forms, by form id. */
    public static SortedMap<String, String> hashes(final List<FormContract> contracts) {
        final SortedMap<String, String> hashes = new TreeMap<>();
        for (final FormContract contract : contracts) {
            hashes.put(contract.formId(), ContractHash.of(contract));
        }
        return hashes;
    }

    public static SortedMap<String, String> read(final Path lockFile) {
        if (!Files.isRegularFile(lockFile)) {
            throw new FormContractException("Lock file not found: " + lockFile);
        }
        try {
            final Lock lock = JSON.readValue(lockFile.toFile(), Lock.class);
            if (lock.forms() == null) {
                throw new FormContractException("The lock file has no forms: " + lockFile);
            }
            return new TreeMap<>(lock.forms());
        } catch (final IOException e) {
            throw new FormContractException("Not a readable lock file: " + lockFile, e);
        }
    }

    public static void write(final Path lockFile, final SortedMap<String, String> hashes) {
        try {
            Files.createDirectories(lockFile.toAbsolutePath().getParent());
            Files.writeString(lockFile, JSON.writeValueAsString(new Lock(hashes)) + System.lineSeparator());
        } catch (final IOException e) {
            throw new FormContractException("Cannot write the lock file " + lockFile, e);
        }
    }

    private record Lock(Map<String, String> forms) {}
}
