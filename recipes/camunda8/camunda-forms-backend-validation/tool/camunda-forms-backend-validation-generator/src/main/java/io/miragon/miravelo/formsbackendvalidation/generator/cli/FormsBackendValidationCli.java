package io.miragon.miravelo.formsbackendvalidation.generator.cli;

import io.miragon.miravelo.formsbackendvalidation.generator.FormContractException;
import io.miragon.miravelo.formsbackendvalidation.generator.code.ContractSources;
import io.miragon.miravelo.formsbackendvalidation.generator.code.SourceWriter;
import io.miragon.miravelo.formsbackendvalidation.generator.contract.ContractDiff;
import io.miragon.miravelo.formsbackendvalidation.generator.contract.ContractLock;
import io.miragon.miravelo.formsbackendvalidation.generator.contract.FormContract;
import io.miragon.miravelo.formsbackendvalidation.generator.form.FormModel;
import io.miragon.miravelo.formsbackendvalidation.generator.form.FormReader;
import io.miragon.miravelo.formsbackendvalidation.generator.gateway.GatewayConditions;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.stream.Collectors;

/**
 * Entry point with three commands; {@code <resourcesDir>} is the classpath folder that holds the {@code .form} and
 * {@code .bpmn} files, e.g. {@code src/main/resources/bpmn}:
 *
 * <ul>
 *   <li>{@code generate <resourcesDir> <sourceRoot> <package>}: checks the gateway conditions against the forms, then
 *       writes the Java contract of every form;
 *   <li>{@code verify-lock <resourcesDir> <lockFile>}: fails when the contract hash of a form differs from the lock;
 *   <li>{@code update-lock <resourcesDir> <lockFile>}: writes the current hashes into the lock.
 * </ul>
 */
public final class FormsBackendValidationCli {

    static final String UPDATE_COMMAND = "./mvnw -B verify -Dcamunda-forms-backend-validation.update-lock";

    private static final String USAGE = "Usage: generate <resourcesDir> <sourceRoot> <package>"
            + " | verify-lock <resourcesDir> <lockFile> | update-lock <resourcesDir> <lockFile>";
    private static final Map<String, Integer> ARGUMENTS = Map.of("generate", 4, "verify-lock", 3, "update-lock", 3);

    private FormsBackendValidationCli() {}

    public static void main(final String[] args) {
        if (args.length == 0 || !Integer.valueOf(args.length).equals(ARGUMENTS.get(args[0]))) {
            throw new FormContractException(USAGE);
        }
        final Path resourcesDir = Path.of(args[1]);
        final List<FormModel> forms = new FormReader().readAll(resourcesDir);
        switch (args[0]) {
            case "generate" -> generate(resourcesDir, forms, Path.of(args[2]), args[3]);
            case "verify-lock" -> verifyLock(forms, Path.of(args[2]));
            default -> ContractLock.write(Path.of(args[2]), hashes(forms));
        }
    }

    private static void generate(
            final Path resourcesDir, final List<FormModel> forms, final Path sourceRoot, final String packageName) {
        final List<String> violations = GatewayConditions.violations(resourcesDir, forms);
        if (!violations.isEmpty()) {
            throw new FormContractException("Gateway conditions compare values their forms do not offer:\n"
                    + violations.stream().map(violation -> "  - " + violation).collect(Collectors.joining("\n")));
        }
        SourceWriter.write(ContractSources.of(forms, packageName), sourceRoot, packageName);
    }

    private static void verifyLock(final List<FormModel> forms, final Path lockFile) {
        final List<String> changes = ContractDiff.between(ContractLock.read(lockFile), hashes(forms));
        if (changes.isEmpty()) {
            return;
        }
        throw new FormContractException("The form contracts differ from " + lockFile + ":\n"
                + changes.stream().map(change -> "  - " + change).collect(Collectors.joining("\n"))
                + "\nA changed contract can break the process tests, the gateways that compare option values, the"
                + " backend and running instances. After checking them, update the lock: " + UPDATE_COMMAND);
    }

    private static SortedMap<String, String> hashes(final List<FormModel> forms) {
        return ContractLock.hashes(forms.stream().map(FormContract::of).toList());
    }
}
