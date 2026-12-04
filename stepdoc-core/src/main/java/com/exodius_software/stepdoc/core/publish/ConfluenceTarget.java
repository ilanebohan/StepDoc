package com.exodius_software.stepdoc.core.publish;

import java.net.URI;
import java.util.Locale;
import java.util.Objects;

import com.exodius_software.stepdoc.core.util.EnumNames;

/**
 * The Confluence page the catalog is published to.
 *
 * @param type        which Confluence the site runs, since the two have different APIs
 * @param baseUrl     the Confluence site: {@code https://bookshop.atlassian.net/wiki} for Cloud
 *                    ({@code /wiki} included), the address of the site with its context path
 *                    for Data Center; HTTPS only, since the token travels with every request, except for
 *                    {@code localhost}
 * @param spaceKey    key of the space holding the page
 * @param title       title of the page; the page is found by this exact title in the space
 * @param parentTitle title of the page to create it under, empty for the root of the space;
 *                    only used when the page is created
 * @param pageId      id of the page, empty to find it by title; a page given by id is updated
 *                    even if StepDoc did not create it
 */
public record ConfluenceTarget(Type type, URI baseUrl, String spaceKey, String title, String parentTitle, String pageId) {

    /** Which Confluence a site runs. */
    public enum Type {
        /** Confluence Cloud, on {@code atlassian.net}: REST API v2. */
        CLOUD,
        /** Confluence Data Center or Server, hosted by a company: REST API v1. */
        DATA_CENTER;

        /** Case-insensitive lookup, for build tool configuration: {@code cloud}, {@code data-center}. */
        public static Type fromName(String name) {
            return EnumNames.fromName(Type.class, name, "confluence type");
        }
    }

    public ConfluenceTarget {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(baseUrl, "baseUrl");
        Objects.requireNonNull(parentTitle, "parentTitle");
        Objects.requireNonNull(pageId, "pageId");
        if (!secure(baseUrl)) {
            throw new IllegalArgumentException("confluence baseUrl must be an https URL, such as"
                    + " https://bookshop.atlassian.net/wiki (http is only accepted for localhost), but was '"
                    + baseUrl + "'");
        }
        spaceKey = required(spaceKey, "spaceKey");
        title = required(title, "title");
        parentTitle = parentTitle.trim();
        pageId = pageId.trim();
        String path = baseUrl.toString();
        baseUrl = URI.create(path.endsWith("/") ? path.substring(0, path.length() - 1) : path);
    }

    /**
     * HTTPS, or HTTP to this machine: the token never travels in clear over a network, and a
     * Confluence started locally for a test needs no certificate.
     */
    private static boolean secure(URI url) {
        String scheme = String.valueOf(url.getScheme()).toLowerCase(Locale.ROOT);
        String host = url.getHost();
        if (host == null) {
            return false;
        }
        boolean local = host.equalsIgnoreCase("localhost") || host.equals("127.0.0.1") || host.equals("[::1]");
        return scheme.equals("https") || (scheme.equals("http") && local);
    }

    private static String required(String value, String setting) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("confluence " + setting + " is required");
        }
        return value.trim();
    }
}
