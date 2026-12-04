package com.exodius_software.stepdoc.core.publish;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.exodius_software.stepdoc.core.publish.ConfluenceClient.Page;
import com.exodius_software.stepdoc.core.publish.ConfluenceClient.Property;
import com.exodius_software.stepdoc.core.publish.LocalConfluenceServer.Request;

class DataCenterConfluenceClientTest {

    private LocalConfluenceServer server;
    private DataCenterConfluenceClient client;

    @BeforeEach
    void startServer() throws Exception {
        server = new LocalConfluenceServer();
        client = new DataCenterConfluenceClient(server.site("/confluence"), new ConfluenceCredentials("", "pat-123"),
                duration -> { });
    }

    @AfterEach
    void stopServer() {
        server.close();
    }

    @Test
    void sendsAPersonalAccessTokenAsABearerTokenAndFindsTheSpaceByKey() throws Exception {
        server.answer(200, "{\"key\":\"SHOP\",\"name\":\"Bookshop\"}");

        Optional<String> space = client.spaceId("SHOP");

        assertThat(space).contains("SHOP");
        assertThat(server.requests).containsExactly(
                new Request("GET", "/confluence/rest/api/space/SHOP", "Bearer pat-123", ""));
    }

    @Test
    void sendsAUserAndPasswordAsBasicAuthentication() throws Exception {
        DataCenterConfluenceClient withPassword = new DataCenterConfluenceClient(server.site(""),
                new ConfluenceCredentials("ana", "secret"), duration -> { });
        server.answer(200, "{\"key\":\"SHOP\"}");

        withPassword.spaceId("SHOP");

        assertThat(server.requests.get(0).authorization()).isEqualTo("Basic "
                + Base64.getEncoder().encodeToString("ana:secret".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void findsNoSpaceWhenConfluenceAnswers404() throws Exception {
        server.answer(404, "{\"message\":\"No space with key : NOPE\"}");

        assertThat(client.spaceId("NOPE")).isEmpty();
    }

    @Test
    void searchesCurrentPagesByExactTitleWithTheirVersion() throws Exception {
        server.answer(200, "{\"results\":[{\"id\":\"7\",\"title\":\"Bookshop steps\",\"version\":{\"number\":3},"
                + "\"_links\":{\"webui\":\"/display/SHOP/Bookshop+steps\"}}]}");

        List<Page> pages = client.pagesTitled("SHOP", "Bookshop steps");

        assertThat(pages).containsExactly(new Page("7", "Bookshop steps", 3, "/display/SHOP/Bookshop+steps"));
        assertThat(server.requests.get(0).uri()).isEqualTo("/confluence/rest/api/content?type=page&spaceKey=SHOP"
                + "&title=Bookshop+steps&status=current&expand=version&limit=25");
    }

    @Test
    void readsAPageWithItsVersion() throws Exception {
        server.answer(200, "{\"id\":\"7\",\"title\":\"Bookshop steps\",\"version\":{\"number\":3}}");

        assertThat(client.page("7")).contains(new Page("7", "Bookshop steps", 3, ""));
        assertThat(server.requests.get(0).uri()).isEqualTo("/confluence/rest/api/content/7?expand=version");
    }

    @Test
    void createsAPageUnderItsParent() throws Exception {
        server.answer(200, "{\"id\":\"8\",\"title\":\"Bookshop steps\",\"version\":{\"number\":1}}");

        client.create("SHOP", "7", "Bookshop steps", "<p>Cart</p>");

        assertThat(server.requests.get(0).method()).isEqualTo("POST");
        assertThat(server.requests.get(0).body()).isEqualTo("{\"type\":\"page\",\"title\":\"Bookshop steps\","
                + "\"space\":{\"key\":\"SHOP\"},\"ancestors\":[{\"id\":\"7\"}],"
                + "\"body\":{\"storage\":{\"representation\":\"storage\",\"value\":\"<p>Cart</p>\"}}}");
    }

    @Test
    void createsAPageAtTheRootOfTheSpace() throws Exception {
        server.answer(200, "{\"id\":\"8\"}");

        client.create("SHOP", "", "Bookshop steps", "<p/>");

        assertThat(server.requests.get(0).body()).doesNotContain("ancestors");
    }

    @Test
    void updatesAPageAsItsNextVersion() throws Exception {
        server.answer(200, "{\"id\":\"8\",\"title\":\"Bookshop steps\",\"version\":{\"number\":4}}");

        client.update(new Page("8", "Bookshop steps", 3, ""), "Bookshop steps", "<p/>", "Published by StepDoc");

        assertThat(server.requests.get(0)).extracting(Request::method, Request::uri)
                .containsExactly("PUT", "/confluence/rest/api/content/8");
        assertThat(server.requests.get(0).body()).endsWith(
                "\"version\":{\"number\":4,\"message\":\"Published by StepDoc\"}}");
    }

    @Test
    void readsAPropertyByKeyOrFindsNone() throws Exception {
        server.answer(200, "{\"id\":\"p1\",\"key\":\"stepdoc-fingerprint\",\"value\":\"sha256:ab\","
                + "\"version\":{\"number\":2}}");
        server.answer(404, "");

        assertThat(client.property("8", "stepdoc-fingerprint")).contains(new Property("p1", "sha256:ab", 2));
        assertThat(client.property("9", "stepdoc-fingerprint")).isEmpty();
        assertThat(server.requests.get(0).uri()).isEqualTo("/confluence/rest/api/content/8/property/stepdoc-fingerprint");
    }

    @Test
    void createsAMissingPropertyAndReplacesAnExistingOneByKey() throws Exception {
        server.answer(200, "{}");
        server.answer(200, "{}");

        client.saveProperty("8", "stepdoc-fingerprint", "sha256:ab", Optional.empty());
        client.saveProperty("8", "stepdoc-fingerprint", "sha256:cd", Optional.of(new Property("p1", "sha256:ab", 2)));

        assertThat(server.requests).extracting(Request::method, Request::uri, Request::body).containsExactly(
                tuple("POST", "/confluence/rest/api/content/8/property",
                        "{\"key\":\"stepdoc-fingerprint\",\"value\":\"sha256:ab\"}"),
                tuple("PUT", "/confluence/rest/api/content/8/property/stepdoc-fingerprint",
                        "{\"key\":\"stepdoc-fingerprint\",\"value\":\"sha256:cd\",\"version\":{\"number\":3}}"));
    }
}
