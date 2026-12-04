package com.exodius_software.stepdoc.maven;

/**
 * The {@code <confluence>} block of {@code stepdoc:publish}. Maven fills the fields by name.
 * No credential here on purpose: they come from environment variables, never from the pom.
 */
public class ConfluenceSettings {

    /** {@code cloud} (default) or {@code data-center}, for a Confluence a company hosts itself. */
    private String type;

    /**
     * The Confluence site: {@code https://bookshop.atlassian.net/wiki} for Cloud ({@code /wiki}
     * included), the address of the site with its context path for Data Center.
     */
    private String baseUrl;

    /** Key of the space holding the page. */
    private String spaceKey;

    /** Title of the page, also used to find it in the space. */
    private String title;

    /** Title of the page to create it under. Only used when the page is created. */
    private String parentTitle;

    /** Id of the page, to publish to a page StepDoc did not create, or that was renamed. */
    private String pageId;

    String type() {
        return type == null || type.isBlank() ? "cloud" : type;
    }

    String baseUrl() {
        return baseUrl;
    }

    String spaceKey() {
        return spaceKey;
    }

    String title() {
        return title;
    }

    String parentTitle() {
        return parentTitle == null ? "" : parentTitle;
    }

    String pageId() {
        return pageId == null ? "" : pageId;
    }
}
