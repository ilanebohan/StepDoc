package com.exodius_software.stepdoc.core.publish;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import com.exodius_software.stepdoc.core.model.StepCatalog;
import com.exodius_software.stepdoc.core.publish.ConfluenceClient.Page;
import com.exodius_software.stepdoc.core.publish.ConfluenceClient.Property;
import com.exodius_software.stepdoc.core.render.OutputFormat;
import com.exodius_software.stepdoc.core.render.RenderOptions;
import com.exodius_software.stepdoc.core.usage.StepUsage;

/**
 * Publishes a catalog to one Confluence page: creates it when it is missing, replaces its content
 * when the catalog changed, and leaves it alone otherwise.
 *
 * <p>Every page StepDoc publishes carries a content property holding a fingerprint of what was
 * sent. It tells that the catalog did not change, so that publishing from every build does not
 * pile up identical versions. It also marks the page as StepDoc's: a page found by its title
 * without that mark was written by someone else, and is never overwritten unless its id is
 * given explicitly.
 */
public final class ConfluencePublisher {

    static final String FINGERPRINT_PROPERTY = "stepdoc-fingerprint";
    static final String VERSION_MESSAGE = "Published by StepDoc";

    private final ConfluenceClient client;

    ConfluencePublisher(ConfluenceClient client) {
        this.client = client;
    }

    /**
     * A publisher talking to the Confluence site of {@code target}.
     *
     * @throws IllegalArgumentException when Confluence Cloud is given a token without a user
     */
    public static ConfluencePublisher connectingTo(ConfluenceTarget target, ConfluenceCredentials credentials) {
        ConfluenceHttp.Sleeper sleeper = duration -> Thread.sleep(duration.toMillis());
        return new ConfluencePublisher(switch (target.type()) {
            case CLOUD -> {
                if (credentials.user().isEmpty()) {
                    throw new IllegalArgumentException("Confluence Cloud needs the email of the account along"
                            + " with its API token");
                }
                yield new CloudConfluenceClient(target.baseUrl(), credentials, sleeper);
            }
            case DATA_CENTER -> new DataCenterConfluenceClient(target.baseUrl(), credentials, sleeper);
        });
    }

    /**
     * Renders the catalog in storage format and publishes it to the target page.
     *
     * @throws ConfluenceException when Confluence cannot be reached or refuses a request, or when
     *                             publishing would overwrite a page StepDoc does not own
     */
    public PublishResult publish(StepCatalog catalog, RenderOptions options, ConfluenceTarget target)
            throws ConfluenceException {
        return publish(catalog, StepUsage.NOT_REQUESTED, options, target);
    }

    /**
     * Same, with the usage of each step shown on the page.
     *
     * @param usage where the feature files use each step, see {@link com.exodius_software.stepdoc.core.render.CatalogRenderer}
     * @throws ConfluenceException as above
     */
    public PublishResult publish(StepCatalog catalog, StepUsage usage, RenderOptions options, ConfluenceTarget target)
            throws ConfluenceException {
        String body = OutputFormat.CONFLUENCE.renderer().render(catalog, usage, options);
        String fingerprint = fingerprint(body);
        String spaceId = client.spaceId(target.spaceKey()).orElseThrow(() -> new ConfluenceException(
                "Confluence space '" + target.spaceKey() + "' not found, or the user cannot see it"));

        Optional<Page> existing = target.pageId().isEmpty()
                ? pageTitled(spaceId, target.title(), target)
                : Optional.of(client.page(target.pageId()).orElseThrow(() -> new ConfluenceException(
                        "Confluence page " + target.pageId() + " (pageId) not found, or the user cannot see it")));
        if (existing.isEmpty()) {
            Page created = client.create(spaceId, parentId(spaceId, target), target.title(), body);
            client.saveProperty(created.id(), FINGERPRINT_PROPERTY, fingerprint, Optional.empty());
            return new PublishResult(PublishResult.Outcome.CREATED, url(target, created));
        }

        Page page = existing.get();
        Optional<Property> mark = client.property(page.id(), FINGERPRINT_PROPERTY);
        if (mark.isEmpty() && target.pageId().isEmpty()) {
            throw new ConfluenceException("Confluence page '" + target.title() + "' in space " + target.spaceKey()
                    + " was not published by StepDoc, so it is left untouched. Choose another title, or set"
                    + " pageId to " + page.id() + " to replace its content.");
        }
        if (mark.isPresent() && mark.get().value().equals(fingerprint) && page.title().equals(target.title())) {
            return new PublishResult(PublishResult.Outcome.UP_TO_DATE, url(target, page));
        }
        Page updated = client.update(page, target.title(), body, VERSION_MESSAGE);
        client.saveProperty(page.id(), FINGERPRINT_PROPERTY, fingerprint, mark);
        return new PublishResult(PublishResult.Outcome.UPDATED, url(target, updated));
    }

    private Optional<Page> pageTitled(String spaceId, String title, ConfluenceTarget target)
            throws ConfluenceException {
        List<Page> pages = client.pagesTitled(spaceId, title);
        if (pages.size() > 1) {
            throw new ConfluenceException(pages.size() + " Confluence pages are titled '" + title + "' in space "
                    + target.spaceKey() + ": set pageId to say which one to publish to");
        }
        return pages.stream().findFirst();
    }

    private String parentId(String spaceId, ConfluenceTarget target) throws ConfluenceException {
        if (target.parentTitle().isEmpty()) {
            return "";
        }
        List<Page> parents = client.pagesTitled(spaceId, target.parentTitle());
        if (parents.size() != 1) {
            throw new ConfluenceException("Confluence parent page '" + target.parentTitle() + "' (parentTitle) "
                    + (parents.isEmpty() ? "not found" : "is ambiguous") + " in space " + target.spaceKey()
                    + ": nothing was created");
        }
        return parents.get(0).id();
    }

    private static String url(ConfluenceTarget target, Page page) {
        return page.webUi().isEmpty() ? target.baseUrl() + "/pages/viewpage.action?pageId=" + page.id()
                : target.baseUrl() + page.webUi();
    }

    private static String fingerprint(String body) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(body.getBytes(StandardCharsets.UTF_8));
            return "sha256:" + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every Java runtime provides SHA-256", e);
        }
    }
}
