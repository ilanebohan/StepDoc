package com.exodius_software.stepdoc.core.render;

import com.exodius_software.stepdoc.core.model.StepCatalog;
import com.exodius_software.stepdoc.core.usage.StepUsage;

/**
 * Turns a catalog into a document. Output only depends on the catalog, its usage and the
 * options (no date, no machine-specific path), so regenerating unchanged sources changes nothing.
 */
public interface CatalogRenderer {

    /**
     * @param usage where the feature files use each step; {@link StepUsage#NOT_REQUESTED} when
     *              usage is not shown, and the document then says nothing about it
     */
    String render(StepCatalog catalog, StepUsage usage, RenderOptions options);

    /** The document without usage. */
    default String render(StepCatalog catalog, RenderOptions options) {
        return render(catalog, StepUsage.NOT_REQUESTED, options);
    }
}
