package com.exodius_software.stepdoc.maven;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Set;

import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;

import com.exodius_software.stepdoc.core.DocumentationGenerator;
import com.exodius_software.stepdoc.core.DocumentationGenerator.OutputSettings;
import com.exodius_software.stepdoc.core.DocumentationPublisher;
import com.exodius_software.stepdoc.core.SourceSettings;
import com.exodius_software.stepdoc.core.model.Problem;
import com.exodius_software.stepdoc.core.model.StepCatalog;
import com.exodius_software.stepdoc.core.publish.ConfluenceCredentials;
import com.exodius_software.stepdoc.core.publish.ConfluencePublisher;
import com.exodius_software.stepdoc.core.publish.ConfluenceTarget;
import com.exodius_software.stepdoc.core.publish.PublishResult;
import com.exodius_software.stepdoc.core.render.GroupBy;
import com.exodius_software.stepdoc.core.render.OutputFormat;
import com.exodius_software.stepdoc.core.render.RenderOptions;

/**
 * Publishes the step catalog to a Confluence page, Cloud or Data Center: creates it, updates it when the steps
 * changed, or leaves it alone. Bound to no phase, so a build never publishes by surprise: run it
 * on purpose, by hand or from a CI job.
 *
 * <p>The account comes from environment variables, never from the pom: for Cloud,
 * {@value #USER_VARIABLE} (its email) and {@value #TOKEN_VARIABLE} (an Atlassian API token); for
 * Data Center, {@value #TOKEN_VARIABLE} alone (a personal access token).
 */
@Mojo(name = "publish", threadSafe = true)
public class PublishMojo extends AbstractStepDocMojo {

    static final String USER_VARIABLE = "STEPDOC_CONFLUENCE_USER";
    static final String TOKEN_VARIABLE = "STEPDOC_CONFLUENCE_TOKEN";

    /** The page to publish to: {@code baseUrl}, {@code spaceKey}, {@code title}, optional {@code parentTitle} and {@code pageId}. */
    @Parameter(required = true)
    private ConfluenceSettings confluence;

    /**
     * Writes the page body to {@code outputDirectory} and says where it would go, without
     * calling Confluence nor needing credentials.
     */
    @Parameter(property = "stepdoc.publish.dryRun", defaultValue = "false")
    private boolean dryRun;

    /** Where {@code dryRun} writes the page body. */
    @Parameter(property = "stepdoc.outputDirectory", defaultValue = "${project.build.directory}/stepdoc")
    private File outputDirectory;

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

    @Override
    protected void run(SourceSettings sources) throws IOException {
        ConfluenceTarget target = target();
        RenderOptions options = new RenderOptions(target.title(), GroupBy.fromName(groupBy), showSourceLocation,
                showProblems, showUsage, "");
        if (dryRun) {
            DocumentationGenerator.Result result = new DocumentationGenerator().generate(sources,
                    paths(featureDirectories), new OutputSettings(outputDirectory.toPath(), "steps", Set.of(OutputFormat.CONFLUENCE)), options);
            logProblems(result.catalog());
            logUsage(result.usage());
            getLog().info("StepDoc: dry run, nothing sent. Page '" + target.title() + "' of space "
                    + target.spaceKey() + " would get " + result.writtenFiles().get(0));
            return;
        }
        ConfluencePublisher confluencePublisher = ConfluencePublisher.connectingTo(target, credentials(target));
        DocumentationPublisher.Result result = new DocumentationPublisher(confluencePublisher)
                .publish(sources, paths(featureDirectories), options, target);
        logProblems(result.catalog());
        logUsage(result.usage());
        PublishResult publication = result.publication();
        getLog().info("StepDoc: " + result.catalog().steps().size() + " step(s), page " + switch (publication.outcome()) {
            case CREATED -> "created";
            case UPDATED -> "updated";
            case UP_TO_DATE -> "already up to date";
        } + ": " + publication.pageUrl());
    }

    private ConfluenceTarget target() {
        if (confluence == null || confluence.baseUrl() == null) {
            throw new IllegalArgumentException("confluence baseUrl is required");
        }
        try {
            return new ConfluenceTarget(ConfluenceTarget.Type.fromName(confluence.type()), new URI(confluence.baseUrl().trim()), confluence.spaceKey(),
                    confluence.title(), confluence.parentTitle(), confluence.pageId());
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("confluence baseUrl is not a valid URL: " + e.getMessage(), e);
        }
    }

    private static ConfluenceCredentials credentials(ConfluenceTarget target) {
        String user = System.getenv(USER_VARIABLE);
        String token = System.getenv(TOKEN_VARIABLE);
        boolean cloud = target.type() == ConfluenceTarget.Type.CLOUD;
        if (token == null || token.isBlank() || (cloud && (user == null || user.isBlank()))) {
            throw new IllegalArgumentException(cloud
                    ? "set the environment variables " + USER_VARIABLE + " (the email of the Atlassian account) and "
                            + TOKEN_VARIABLE + " (one of its API tokens)"
                    : "set the environment variable " + TOKEN_VARIABLE + " to a personal access token of"
                            + " Confluence (or " + USER_VARIABLE + " and " + TOKEN_VARIABLE + " to a user and its"
                            + " password)");
        }
        return new ConfluenceCredentials(user, token);
    }

    private void logProblems(StepCatalog catalog) {
        for (Problem problem : catalog.problems()) {
            getLog().warn("StepDoc: " + problem.location() + " " + problem.message());
        }
    }
}
