package com.exodius_software.stepdoc.core.publish;

import java.util.List;
import java.util.Optional;

/** The few Confluence operations a publication needs, so the publisher can be tested without a server. */
interface ConfluenceClient {

    /**
     * A page, as much of it as a publication needs.
     *
     * @param webUi path of the page in the browser, relative to the site URL
     */
    record Page(String id, String title, int version, String webUi) {
    }

    /** A content property of a page: a small JSON value stored next to it. */
    record Property(String id, String value, int version) {
    }

    /** The id of a space, from its key. */
    Optional<String> spaceId(String spaceKey) throws ConfluenceException;

    /** Current pages of the space with exactly this title. */
    List<Page> pagesTitled(String spaceId, String title) throws ConfluenceException;

    /** A page by id, empty when it does not exist. */
    Optional<Page> page(String pageId) throws ConfluenceException;

    /**
     * Creates a page.
     *
     * @param parentId the parent page, empty for the root of the space
     */
    Page create(String spaceId, String parentId, String title, String storageBody) throws ConfluenceException;

    /** Replaces the title and content of a page, as its next version. */
    Page update(Page page, String title, String storageBody, String versionMessage) throws ConfluenceException;

    /** A string property of a page, empty when the page has none with this key. */
    Optional<Property> property(String pageId, String key) throws ConfluenceException;

    /**
     * Creates the property, or replaces its value when it exists.
     *
     * @param existing the property as currently stored, empty to create it
     */
    void saveProperty(String pageId, String key, String value, Optional<Property> existing) throws ConfluenceException;
}
