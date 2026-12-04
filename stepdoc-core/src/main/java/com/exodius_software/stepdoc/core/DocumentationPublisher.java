package com.exodius_software.stepdoc.core;

import java.io.IOException;

import com.exodius_software.stepdoc.core.model.StepCatalog;
import com.exodius_software.stepdoc.core.parser.StepDefinitionParser;
import com.exodius_software.stepdoc.core.publish.ConfluencePublisher;
import com.exodius_software.stepdoc.core.publish.ConfluenceTarget;
import com.exodius_software.stepdoc.core.publish.PublishResult;
import com.exodius_software.stepdoc.core.render.RenderOptions;

/** Scans the step definitions and publishes their catalog, to Confluence for now. */
public final class DocumentationPublisher {

    /** What was published, so the caller can report it. */
    public record Result(StepCatalog catalog, PublishResult publication) {
    }

    private final StepDefinitionParser parser = new StepDefinitionParser();
    private final ConfluencePublisher confluence;

    /** @param confluence where to publish, see {@link ConfluencePublisher#connectingTo} */
    public DocumentationPublisher(ConfluencePublisher confluence) {
        this.confluence = confluence;
    }

    /**
     * @param target the page, as given to {@link ConfluencePublisher#connectingTo}
     * @throws IOException when a source cannot be read, or Confluence refuses the publication
     */
    public Result publish(SourceSettings sources, RenderOptions options,
                          ConfluenceTarget target) throws IOException {
        StepCatalog catalog = parser.parseDirectories(sources.roots(), sources.encoding());
        return new Result(catalog, confluence.publish(catalog, options, target));
    }
}
