package io.miragon.miravelo.formsbackendvalidation.generator.code;

import static io.miragon.miravelo.formsbackendvalidation.generator.code.GeneratedSource.INDENT;
import static io.miragon.miravelo.formsbackendvalidation.generator.code.GeneratedSource.RUNTIME_PACKAGE;

import io.miragon.miravelo.formsbackendvalidation.generator.form.FormModel;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** All sources of a set of forms: per form the form class and the submission, plus the registry {@code GeneratedForms}. */
public final class ContractSources {

    static final String REGISTRY_CLASS = "GeneratedForms";

    private ContractSources() {}

    public static List<GeneratedSource> of(final List<FormModel> forms, final String packageName) {
        final List<GeneratedSource> sources = new ArrayList<>();
        for (final FormModel form : forms) {
            sources.add(new FormClassSource(form, packageName).render());
            sources.add(new SubmissionSource(form, packageName).render());
        }
        sources.add(registry(forms, packageName));
        return sources;
    }

    private static GeneratedSource registry(final List<FormModel> forms, final String packageName) {
        final String entries = forms.stream()
                .map(form -> INDENT + INDENT + FormClassSource.className(form) + ".CONTRACT")
                .collect(Collectors.joining(",\n"));
        final String content = GeneratedSource.header("every form of the example")
                + "package " + packageName + ";\n\n"
                + "import " + RUNTIME_PACKAGE + ".FormId;\n"
                + "import " + RUNTIME_PACKAGE + ".RegisteredForm;\n"
                + "import java.util.List;\n"
                + "import java.util.Optional;\n\n"
                + "/** Every form with a generated contract. */\n"
                + "public final class " + REGISTRY_CLASS + " {\n\n"
                + INDENT + "public static final List<RegisteredForm<?>> ALL = List.of(\n" + entries + ");\n\n"
                + INDENT + "private " + REGISTRY_CLASS + "() {}\n\n"
                + INDENT + "public static Optional<RegisteredForm<?>> byFormId(final FormId formId) {\n"
                + INDENT + INDENT + "return ALL.stream()\n"
                + INDENT + INDENT + INDENT + INDENT + ".filter(form -> form.definition().formId().equals(formId))\n"
                + INDENT + INDENT + INDENT + INDENT + ".findFirst();\n"
                + INDENT + "}\n"
                + "}\n";
        return new GeneratedSource(REGISTRY_CLASS, content);
    }
}
