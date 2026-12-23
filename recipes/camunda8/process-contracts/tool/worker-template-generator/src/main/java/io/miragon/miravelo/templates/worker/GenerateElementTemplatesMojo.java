package io.miragon.miravelo.templates.worker;

import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.MavenProject;

/**
 * Generates one element template per annotated job worker of the project.
 *
 * <p>Binds to process-classes, so every build derives the templates from the compiled classes. The workers are
 * found by their annotations — no list to maintain in the POM.
 */
@Mojo(
        name = "generate",
        defaultPhase = LifecyclePhase.PROCESS_CLASSES,
        requiresDependencyResolution = ResolutionScope.COMPILE_PLUS_RUNTIME,
        threadSafe = true)
public class GenerateElementTemplatesMojo extends AbstractMojo {

    @Parameter(defaultValue = "${project}", readonly = true, required = true)
    private MavenProject project;

    /**
     * Where the templates are written. Next to the models, so every modeler finds them. The directory holds the
     * worker templates only: a {@code *.json} in it that no worker generates any more is deleted.
     */
    @Parameter(
            property = "elementTemplates.outputDirectory",
            defaultValue = "${project.basedir}/src/main/resources/bpmn/.camunda/element-templates/workers")
    private String outputDirectory;

    /** Fail when the project has no annotated worker at all, which is almost always a mistake. */
    @Parameter(property = "elementTemplates.failOnEmpty", defaultValue = "true")
    private boolean failOnEmpty;

    /** Skip generation, for example while working on something else. */
    @Parameter(property = "elementTemplates.skip", defaultValue = "false")
    private boolean skip;

    @Override
    public void execute() throws MojoExecutionException {
        if (skip) {
            getLog().info("Skipping element template generation");
            return;
        }
        final Path classes = Path.of(project.getBuild().getOutputDirectory());
        if (!Files.isDirectory(classes)) {
            getLog().info("No compiled classes in " + classes + ", nothing to generate");
            return;
        }
        final Path output = Path.of(outputDirectory);

        try (URLClassLoader classLoader = projectClassLoader()) {
            final var templates = new ElementTemplateGenerator(classLoader).generate(classes);
            if (templates.isEmpty()) {
                if (failOnEmpty) {
                    throw new MojoExecutionException(
                            "No class annotated with @ElementTemplate below " + classes
                                    + ". Annotate a worker, or set elementTemplates.failOnEmpty to false.");
                }
                getLog().info("No annotated worker found, nothing to generate");
                return;
            }
            Files.createDirectories(output);
            final Set<Path> written = new HashSet<>();
            for (final var template : templates) {
                final Path file = output.resolve(template.fileName());
                Files.writeString(file, template.json(), StandardCharsets.UTF_8);
                written.add(file);
                getLog().info("Generated " + template.fileName());
            }
            removeStale(output, written);
        } catch (final IOException e) {
            throw new MojoExecutionException("Cannot write the element templates to " + output, e);
        } catch (final RuntimeException e) {
            throw new MojoExecutionException(e.getMessage(), e);
        }
    }

    /** Deletes the templates of workers that no longer exist, so the git diff of the build shows them as removed. */
    private void removeStale(final Path output, final Set<Path> written) throws IOException {
        try (Stream<Path> files = Files.list(output)) {
            for (final Path file : files.filter(f -> f.toString().endsWith(".json"))
                    .filter(f -> !written.contains(f))
                    .toList()) {
                Files.delete(file);
                getLog().info("Removed " + file.getFileName());
            }
        }
    }

    /**
     * The project's own classes plus its compile classpath, with the plugin's own loader as parent — so
     * {@code @ElementTemplate} resolves to the same class the generator holds.
     */
    private URLClassLoader projectClassLoader() throws MojoExecutionException {
        final List<URL> urls = new ArrayList<>();
        try {
            for (final String element : project.getCompileClasspathElements()) {
                urls.add(Path.of(element).toUri().toURL());
            }
        } catch (final MalformedURLException | org.apache.maven.artifact.DependencyResolutionRequiredException e) {
            throw new MojoExecutionException("Cannot build the project classpath", e);
        }
        return new URLClassLoader(urls.toArray(URL[]::new), getClass().getClassLoader());
    }
}
