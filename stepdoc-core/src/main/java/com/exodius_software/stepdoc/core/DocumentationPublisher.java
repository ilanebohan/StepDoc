package com.exodius_software.stepdoc.core;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import com.exodius_software.stepdoc.core.model.StepCatalog;
import com.exodius_software.stepdoc.core.parser.StepDefinitionParser;
import com.exodius_software.stepdoc.core.publish.ConfluencePublisher;
import com.exodius_software.stepdoc.core.publish.ConfluenceTarget;
import com.exodius_software.stepdoc.core.publish.PublishResult;
import com.exodius_software.stepdoc.core.render.RenderOptions;
import com.exodius_software.stepdoc.core.usage.StepUsage;

/** Scans the step definitions and publishes their catalog, to Confluence for now. */
public final class DocumentationPublisher {

    /** What was published, so the caller can report it. */
    public record Result(StepCatalog catalog, StepUsage usage, PublishResult publication) {
    }

    private final StepDefinitionParser parser = new StepDefinitionParser();
    private final ConfluencePublisher confluence;

    /** @param confluence where to publish, see {@link ConfluencePublisher#connectingTo} */
    public DocumentationPublisher(ConfluencePublisher confluence) {
        this.confluence = confluence;
    }

    /**
     * @param featureDirectories searched for {@code .feature} files, only read when
     *                           {@link RenderOptions#showUsage()} is set
     * @param target             the page, as given to {@link ConfluencePublisher#connectingTo}
     * @throws IOException when a source cannot be read, or Confluence refuses the publication
     */
    public Result publish(SourceSettings sources, List<Path> featureDirectories, RenderOptions options,
                          ConfluenceTarget target) throws IOException {
        StepCatalog catalog = parser.parseDirectories(sources.roots(), sources.encoding());
        StepUsage usage = DocumentationGenerator.usageOf(catalog, featureDirectories, options);
        return new Result(catalog, usage, confluence.publish(catalog, usage, options, target));
    }
}
