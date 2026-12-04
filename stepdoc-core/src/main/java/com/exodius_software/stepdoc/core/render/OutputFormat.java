package com.exodius_software.stepdoc.core.render;

import com.exodius_software.stepdoc.core.util.EnumNames;

/** Supported documentation formats. */
public enum OutputFormat {

    MARKDOWN("md", new MarkdownRenderer()),
    HTML("html", new HtmlRenderer()),
    /** The body of a Confluence page in storage format, ready for the Confluence REST API. */
    CONFLUENCE("confluence.xml", new ConfluenceStorageRenderer()),
    /** The whole catalog as data, for other tools. */
    JSON("json", new JsonRenderer());

    private final String fileExtension;
    private final CatalogRenderer renderer;

    OutputFormat(String fileExtension, CatalogRenderer renderer) {
        this.fileExtension = fileExtension;
        this.renderer = renderer;
    }

    public String fileExtension() {
        return fileExtension;
    }

    public CatalogRenderer renderer() {
        return renderer;
    }

    /** Case-insensitive lookup, for build tool configuration. */
    public static OutputFormat fromName(String name) {
        return EnumNames.fromName(OutputFormat.class, name, "format");
    }
}
