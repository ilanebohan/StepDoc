package com.exodius_software.stepdoc.core.publish;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.exodius_software.stepdoc.core.model.ExpressionSyntax;
import com.exodius_software.stepdoc.core.model.SourceLocation;
import com.exodius_software.stepdoc.core.model.StepCatalog;
import com.exodius_software.stepdoc.core.model.StepDefinition;
import com.exodius_software.stepdoc.core.model.StepKind;
import com.exodius_software.stepdoc.core.render.RenderOptions;
import com.exodius_software.stepdoc.core.usage.StepUsage;
import com.exodius_software.stepdoc.core.usage.StepUsage.StepUses;

class ConfluencePublisherTest {

    private static final URI SITE = URI.create("https://bookshop.atlassian.net/wiki");

    private final FakeConfluence confluence = new FakeConfluence();
    private final ConfluencePublisher publisher = new ConfluencePublisher(confluence);

    @Nested
    class WhenThePageDoesNotExist {

        @Test
        void createsItAtTheRootOfTheSpaceAndMarksIt() throws Exception {
            PublishResult result = publisher.publish(catalog("I add a book"), RenderOptions.defaults(),
                    target("Bookshop steps", "", ""));

            FakeConfluence.StoredPage page = confluence.pageTitled("Bookshop steps");
            assertThat(result).isEqualTo(new PublishResult(PublishResult.Outcome.CREATED,
                    SITE + "/spaces/SHOP/pages/" + page.id));
            assertThat(page.parentId).isEmpty();
            assertThat(page.body).contains("<code>I add a book</code>");
            assertThat(confluence.properties.get(page.id)).startsWith("sha256:");
        }

        @Test
        void createsItUnderTheParentPage() throws Exception {
            String parentId = confluence.addPage("Test documentation", false);

            publisher.publish(catalog("I add a book"), RenderOptions.defaults(),
                    target("Bookshop steps", "Test documentation", ""));

            assertThat(confluence.pageTitled("Bookshop steps").parentId).isEqualTo(parentId);
        }

        @Test
        void createsNothingWhenTheParentPageIsMissing() {
            assertThatThrownBy(() -> publisher.publish(catalog("I add a book"), RenderOptions.defaults(),
                    target("Bookshop steps", "Test documentation", "")))
                    .isInstanceOf(ConfluenceException.class)
                    .hasMessage("Confluence parent page 'Test documentation' (parentTitle) not found in space SHOP:"
                            + " nothing was created");
            assertThat(confluence.pages).isEmpty();
        }
    }

    @Nested
    class WhenStepDocPublishedThePageBefore {

        @Test
        void replacesItsContentWhenTheCatalogChanged() throws Exception {
            publisher.publish(catalog("I add a book"), RenderOptions.defaults(), target("Bookshop steps", "", ""));
            String firstFingerprint = confluence.properties.values().iterator().next();

            PublishResult result = publisher.publish(catalog("I remove a book"), RenderOptions.defaults(),
                    target("Bookshop steps", "", ""));

            FakeConfluence.StoredPage page = confluence.pageTitled("Bookshop steps");
            assertThat(result.outcome()).isEqualTo(PublishResult.Outcome.UPDATED);
            assertThat(page.version).isEqualTo(2);
            assertThat(page.body).contains("I remove a book").doesNotContain("I add a book");
            assertThat(confluence.versionMessages).containsExactly("Published by StepDoc");
            assertThat(confluence.properties.get(page.id)).isNotEqualTo(firstFingerprint);
        }

        @Test
        void replacesItsContentWhenOnlyTheUsageChanged() throws Exception {
            StepCatalog catalog = catalog("I add a book");
            StepDefinition step = catalog.steps().get(0);
            publisher.publish(catalog, usage(step), RenderOptions.defaults(), target("Bookshop steps", "", ""));

            PublishResult result = publisher.publish(catalog, usage(step, new SourceLocation("cart.feature", 4)),
                    RenderOptions.defaults(), target("Bookshop steps", "", ""));

            assertThat(result.outcome()).isEqualTo(PublishResult.Outcome.UPDATED);
            assertThat(confluence.pageTitled("Bookshop steps").body).contains("<th>Used</th>").contains("1 use");
        }

        @Test
        void addsNoVersionWhenTheCatalogIsUnchanged() throws Exception {
            publisher.publish(catalog("I add a book"), RenderOptions.defaults(), target("Bookshop steps", "", ""));

            PublishResult result = publisher.publish(catalog("I add a book"), RenderOptions.defaults(),
                    target("Bookshop steps", "", ""));

            assertThat(result.outcome()).isEqualTo(PublishResult.Outcome.UP_TO_DATE);
            assertThat(confluence.pageTitled("Bookshop steps").version).isEqualTo(1);
        }
    }

    @Nested
    class WhenSomeoneElseOwnsThePage {

        @Test
        void refusesToOverwriteAPageFoundByTitle() {
            String id = confluence.addPage("Bookshop steps", false);

            assertThatThrownBy(() -> publisher.publish(catalog("I add a book"), RenderOptions.defaults(),
                    target("Bookshop steps", "", "")))
                    .isInstanceOf(ConfluenceException.class)
                    .hasMessage("Confluence page 'Bookshop steps' in space SHOP was not published by StepDoc,"
                            + " so it is left untouched. Choose another title, or set pageId to " + id
                            + " to replace its content.");
            assertThat(confluence.pageTitled("Bookshop steps").version).isEqualTo(1);
        }

        @Test
        void overwritesAPageGivenByIdAndMarksIt() throws Exception {
            String id = confluence.addPage("Old notes", false);

            PublishResult result = publisher.publish(catalog("I add a book"), RenderOptions.defaults(),
                    target("Bookshop steps", "", id));

            assertThat(result.outcome()).isEqualTo(PublishResult.Outcome.UPDATED);
            assertThat(confluence.pages.get(id).title).isEqualTo("Bookshop steps");
            assertThat(confluence.properties).containsKey(id);
        }
    }

    @Test
    void failsWhenTheSpaceDoesNotExist() {
        ConfluenceTarget elsewhere = new ConfluenceTarget(ConfluenceTarget.Type.CLOUD, SITE, "NOPE", "Bookshop steps", "", "");

        assertThatThrownBy(() -> publisher.publish(catalog("I add a book"), RenderOptions.defaults(), elsewhere))
                .isInstanceOf(ConfluenceException.class)
                .hasMessage("Confluence space 'NOPE' not found, or the user cannot see it");
    }

    @Test
    void failsWhenTheGivenPageIdDoesNotExist() {
        assertThatThrownBy(() -> publisher.publish(catalog("I add a book"), RenderOptions.defaults(),
                target("Bookshop steps", "", "999")))
                .isInstanceOf(ConfluenceException.class)
                .hasMessage("Confluence page 999 (pageId) not found, or the user cannot see it");
    }

    @Test
    void failsRatherThanGuessWhenSeveralPagesHaveTheTitle() {
        confluence.addPage("Bookshop steps", true);
        confluence.addPage("Bookshop steps", true);

        assertThatThrownBy(() -> publisher.publish(catalog("I add a book"), RenderOptions.defaults(),
                target("Bookshop steps", "", "")))
                .isInstanceOf(ConfluenceException.class)
                .hasMessage("2 Confluence pages are titled 'Bookshop steps' in space SHOP:"
                        + " set pageId to say which one to publish to");
    }

    private static StepUsage usage(StepDefinition step, SourceLocation... uses) {
        return new StepUsage(List.of(new StepUses(step, List.of(uses))), List.of(), List.of(), List.of(), "");
    }

    private static ConfluenceTarget target(String title, String parentTitle, String pageId) {
        return new ConfluenceTarget(ConfluenceTarget.Type.CLOUD, SITE, "SHOP", title, parentTitle, pageId);
    }

    private static StepCatalog catalog(String expression) {
        StepDefinition step = new StepDefinition("When", StepKind.WHEN, expression,
                ExpressionSyntax.CUCUMBER_EXPRESSION, "", List.of(), "shop.CartSteps", "step",
                new SourceLocation("steps/CartSteps.java", 1));
        return new StepCatalog(List.of(step), List.of());
    }

    /** One space, SHOP, held in memory. */
    private static final class FakeConfluence implements ConfluenceClient {

        static final class StoredPage {
            final String id;
            final String parentId;
            String title;
            String body = "";
            int version = 1;

            StoredPage(String id, String parentId, String title) {
                this.id = id;
                this.parentId = parentId;
                this.title = title;
            }

            Page view() {
                return new Page(id, title, version, "/spaces/SHOP/pages/" + id);
            }
        }

        final Map<String, StoredPage> pages = new LinkedHashMap<>();
        final Map<String, String> properties = new LinkedHashMap<>();
        final List<String> versionMessages = new ArrayList<>();

        String addPage(String title, boolean markedByStepDoc) {
            String id = String.valueOf(100 + pages.size());
            pages.put(id, new StoredPage(id, "", title));
            if (markedByStepDoc) {
                properties.put(id, "sha256:old");
            }
            return id;
        }

        StoredPage pageTitled(String title) {
            return pages.values().stream().filter(page -> page.title.equals(title)).findFirst().orElseThrow();
        }

        @Override
        public Optional<String> spaceId(String spaceKey) {
            return spaceKey.equals("SHOP") ? Optional.of("42") : Optional.empty();
        }

        @Override
        public List<Page> pagesTitled(String spaceId, String title) {
            return pages.values().stream().filter(page -> page.title.equals(title)).map(StoredPage::view).toList();
        }

        @Override
        public Optional<Page> page(String pageId) {
            return Optional.ofNullable(pages.get(pageId)).map(StoredPage::view);
        }

        @Override
        public Page create(String spaceId, String parentId, String title, String storageBody) {
            String id = String.valueOf(100 + pages.size());
            StoredPage page = new StoredPage(id, parentId, title);
            page.body = storageBody;
            pages.put(id, page);
            return page.view();
        }

        @Override
        public Page update(Page page, String title, String storageBody, String versionMessage) {
            StoredPage stored = pages.get(page.id());
            stored.title = title;
            stored.body = storageBody;
            stored.version = page.version() + 1;
            versionMessages.add(versionMessage);
            return stored.view();
        }

        @Override
        public Optional<Property> property(String pageId, String key) {
            return Optional.ofNullable(properties.get(pageId)).map(value -> new Property("p" + pageId, value, 1));
        }

        @Override
        public void saveProperty(String pageId, String key, String value, Optional<Property> existing) {
            assertThat(key).isEqualTo("stepdoc-fingerprint");
            assertThat(existing.isPresent()).isEqualTo(properties.containsKey(pageId));
            properties.put(pageId, value);
        }
    }
}
