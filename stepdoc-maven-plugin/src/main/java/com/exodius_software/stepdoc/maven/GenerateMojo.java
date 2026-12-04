package com.exodius_software.stepdoc.maven;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;

import com.exodius_software.stepdoc.core.DocumentationGenerator;
import com.exodius_software.stepdoc.core.DocumentationGenerator.OutputSettings;
import com.exodius_software.stepdoc.core.SourceSettings;
import com.exodius_software.stepdoc.core.model.Problem;
import com.exodius_software.stepdoc.core.render.GroupBy;
import com.exodius_software.stepdoc.core.render.OutputFormat;
import com.exodius_software.stepdoc.core.render.RenderOptions;
import com.exodius_software.stepdoc.core.util.TextFiles;

/**
 * Generates the step definition documentation of the current project.
 * Problems found in the sources are logged as warnings and never fail the build:
 * that is the job of {@code stepdoc:check}.
 */
@Mojo(name = "generate", defaultPhase = LifecyclePhase.PROCESS_TEST_SOURCES, threadSafe = true)
public class GenerateMojo extends AbstractStepDocMojo {

    /** Directory where the documentation is written. */
    @Parameter(property = "stepdoc.outputDirectory", defaultValue = "${project.build.directory}/stepdoc")
    private File outputDirectory;

    /** Output file name, without extension. */
    @Parameter(property = "stepdoc.fileName", defaultValue = "steps")
    private String fileName;

    /**
     * Formats to generate, comma-separated: {@code markdown}, {@code html}, {@code confluence}
     * (the body of a Confluence page in storage format), {@code json} (the catalog as data).
     */
    @Parameter(property = "stepdoc.formats", defaultValue = "markdown,html")
    private List<String> formats;

    /** Document title. */
    @Parameter(property = "stepdoc.title", defaultValue = RenderOptions.DEFAULT_TITLE)
    private String title;

    /** Sections: {@code class} (one per step class) or {@code keyword} (one per Given, When, Then...). */
    @Parameter(property = "stepdoc.groupBy", defaultValue = "class")
    private String groupBy;

    /** Adds a column with the file and line of each step. */
    @Parameter(property = "stepdoc.showSourceLocation", defaultValue = "true")
    private boolean showSourceLocation;

    /** Adds a section listing what could not be documented. */
    @Parameter(property = "stepdoc.showProblems", defaultValue = "true")
    private boolean showProblems;

    /**
     * Shows where the feature files use each step, and which steps they never use. The
     * documents say nothing about usage when no feature file can be read.
     */
    @Parameter(property = "stepdoc.showUsage", defaultValue = "true")
    private boolean showUsage;

    /** Directories searched, recursively, for the {@code .feature} files read by {@code showUsage}. */
    @Parameter(property = "stepdoc.featureDirectories", defaultValue = "${project.basedir}/src/test/resources")
    private List<File> featureDirectories;

    /** CSS file appended to the default styles of the HTML page. */
    @Parameter(property = "stepdoc.htmlStylesheet")
    private File htmlStylesheet;

    @Override
    protected void run(SourceSettings sources) throws IOException {
        DocumentationGenerator.Result result = new DocumentationGenerator().generate(
                sources,
                paths(featureDirectories),
                new OutputSettings(outputDirectory.toPath(), fileName, outputFormats()),
                renderOptions(sources.encoding()));
        for (Problem problem : result.catalog().problems()) {
            getLog().warn("StepDoc: " + problem.location() + " " + problem.message());
        }
        logUsage(result.usage());
        getLog().info("StepDoc: " + result.catalog().steps().size() + " step(s) documented in "
                + result.writtenFiles());
    }

    private Set<OutputFormat> outputFormats() {
        return formats.stream()
                .filter(format -> !format.isBlank())
                .map(OutputFormat::fromName)
                .collect(Collectors.toSet());
    }

    private RenderOptions renderOptions(Charset encoding) throws IOException {
        String extraCss = htmlStylesheet == null
                ? ""
                : TextFiles.read(htmlStylesheet.toPath(), encoding, "htmlStylesheet");
        return new RenderOptions(title, GroupBy.fromName(groupBy), showSourceLocation, showProblems, showUsage,
                extraCss);
    }
}
