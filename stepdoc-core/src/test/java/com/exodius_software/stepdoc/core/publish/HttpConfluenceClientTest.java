package com.exodius_software.stepdoc.core.publish;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.exodius_software.stepdoc.core.publish.ConfluenceClient.Page;
import com.exodius_software.stepdoc.core.publish.ConfluenceClient.Property;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/** Against a local HTTP server that answers with canned responses and records the requests. */
class HttpConfluenceClientTest {

    private record Request(String method, String uri, String authorization, String body) {
    }

    private record Answer(int status, String body, String retryAfter) {
    }

    private final Deque<Answer> answers = new ArrayDeque<>();
    private final List<Request> requests = new ArrayList<>();
    private final List<Duration> waits = new ArrayList<>();
    private HttpServer server;
    private HttpConfluenceClient client;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", this::handle);
        server.start();
        URI site = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/wiki");
        client = new HttpConfluenceClient(site, new ConfluenceCredentials("ana@bookshop.test", "s3cret-token"),
                waits::add);
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void authenticatesWithTheUserAndTokenAndReadsTheSpaceId() throws Exception {
        answer(200, "{\"results\":[{\"id\":\"42\",\"key\":\"SHOP\"}]}");

        Optional<String> spaceId = client.spaceId("SHOP");

        String expected = "Basic " + Base64.getEncoder()
                .encodeToString("ana@bookshop.test:s3cret-token".getBytes(StandardCharsets.UTF_8));
        assertThat(spaceId).contains("42");
        assertThat(requests).containsExactly(new Request("GET", "/wiki/api/v2/spaces?keys=SHOP", expected, ""));
    }

    @Test
    void findsNoSpaceWhenTheKeyIsUnknown() throws Exception {
        answer(200, "{\"results\":[]}");

        assertThat(client.spaceId("NOPE")).isEmpty();
    }

    @Test
    void searchesCurrentPagesByExactTitle() throws Exception {
        answer(200, "{\"results\":[{\"id\":\"7\",\"title\":\"Bookshop steps\",\"version\":{\"number\":3},"
                + "\"_links\":{\"webui\":\"/spaces/SHOP/pages/7/Bookshop+steps\"}}]}");

        List<Page> pages = client.pagesTitled("42", "Bookshop steps");

        assertThat(pages).containsExactly(new Page("7", "Bookshop steps", 3, "/spaces/SHOP/pages/7/Bookshop+steps"));
        assertThat(requests.get(0).uri())
                .isEqualTo("/wiki/api/v2/pages?space-id=42&title=Bookshop+steps&status=current&limit=25");
    }

    @Test
    void findsNoPageWhenConfluenceAnswers404() throws Exception {
        answer(404, "{\"errors\":[]}");

        assertThat(client.page("7")).isEmpty();
    }

    @Test
    void createsAPageWithAStorageFormatBody() throws Exception {
        answer(200, "{\"id\":\"8\",\"title\":\"Bookshop steps\",\"version\":{\"number\":1}}");

        Page page = client.create("42", "7", "Bookshop steps", "<p>\"Cart\"</p>");

        assertThat(page).isEqualTo(new Page("8", "Bookshop steps", 1, ""));
        assertThat(requests.get(0).method()).isEqualTo("POST");
        assertThat(requests.get(0).body()).isEqualTo("{\"spaceId\":\"42\",\"status\":\"current\","
                + "\"title\":\"Bookshop steps\",\"parentId\":\"7\","
                + "\"body\":{\"representation\":\"storage\",\"value\":\"<p>\\\"Cart\\\"</p>\"}}");
    }

    @Test
    void updatesAPageAsItsNextVersion() throws Exception {
        answer(200, "{\"id\":\"8\",\"title\":\"Bookshop steps\",\"version\":{\"number\":4}}");

        client.update(new Page("8", "Bookshop steps", 3, ""), "Bookshop steps", "<p/>", "Published by StepDoc");

        assertThat(requests.get(0).method()).isEqualTo("PUT");
        assertThat(requests.get(0).uri()).isEqualTo("/wiki/api/v2/pages/8");
        assertThat(requests.get(0).body()).endsWith(
                "\"version\":{\"number\":4,\"message\":\"Published by StepDoc\"}}");
    }

    @Test
    void readsAStringProperty() throws Exception {
        answer(200, "{\"results\":[{\"id\":\"p1\",\"key\":\"stepdoc-fingerprint\",\"value\":\"sha256:ab\","
                + "\"version\":{\"number\":2}}]}");

        Optional<Property> property = client.property("8", "stepdoc-fingerprint");

        assertThat(property).contains(new Property("p1", "sha256:ab", 2));
        assertThat(requests.get(0).uri()).isEqualTo("/wiki/api/v2/pages/8/properties?key=stepdoc-fingerprint");
    }

    @Test
    void createsAMissingPropertyAndReplacesAnExistingOne() throws Exception {
        answer(200, "{}");
        answer(200, "{}");

        client.saveProperty("8", "stepdoc-fingerprint", "sha256:ab", Optional.empty());
        client.saveProperty("8", "stepdoc-fingerprint", "sha256:cd", Optional.of(new Property("p1", "sha256:ab", 2)));

        assertThat(requests).extracting(Request::method, Request::uri, Request::body).containsExactly(
                tuple("POST", "/wiki/api/v2/pages/8/properties",
                        "{\"key\":\"stepdoc-fingerprint\",\"value\":\"sha256:ab\"}"),
                tuple("PUT", "/wiki/api/v2/pages/8/properties/p1",
                        "{\"key\":\"stepdoc-fingerprint\",\"value\":\"sha256:cd\",\"version\":{\"number\":3}}"));
    }

    @Test
    void retriesARateLimitedRequestAfterTheDelayAsked() throws Exception {
        answers.add(new Answer(429, "", "5"));
        answers.add(new Answer(503, "", ""));
        answer(200, "{\"results\":[{\"id\":\"42\"}]}");

        assertThat(client.spaceId("SHOP")).contains("42");
        assertThat(waits).containsExactly(Duration.ofSeconds(5), Duration.ofSeconds(2));
    }

    @Test
    void givesUpAfterThreeRetries() {
        for (int i = 0; i < 4; i++) {
            answers.add(new Answer(503, "Service unavailable", "1000"));
        }

        assertThatThrownBy(() -> client.spaceId("SHOP"))
                .isInstanceOf(ConfluenceException.class)
                .hasMessage("Confluence answered HTTP 503 to GET /spaces?keys=SHOP: Service unavailable");
        assertThat(requests).hasSize(4);
        assertThat(waits).containsExactly(Duration.ofSeconds(30), Duration.ofSeconds(30), Duration.ofSeconds(30));
    }

    @Test
    void waitsTheDefaultDelayWhenRetryAfterIsNotANumberOfSeconds() {
        assertThat(HttpConfluenceClient.waitBeforeRetry(Optional.of("Fri, 04 Dec 2026 12:00:00 GMT")))
                .isEqualTo(Duration.ofSeconds(2));
        assertThat(HttpConfluenceClient.waitBeforeRetry(Optional.empty())).isEqualTo(Duration.ofSeconds(2));
    }

    @Test
    void neverWaitsANegativeDelay() {
        assertThat(HttpConfluenceClient.waitBeforeRetry(Optional.of("-5"))).isEqualTo(Duration.ZERO);
    }

    @Test
    void explainsRefusedCredentialsWithoutShowingTheToken() {
        answer(401, "{\"message\":\"Unauthorized\"}");

        assertThatThrownBy(() -> client.spaceId("SHOP"))
                .isInstanceOf(ConfluenceException.class)
                .hasMessage("Confluence refused the credentials (HTTP 401): check the user and the API token.")
                .hasMessageNotContaining("s3cret-token");
    }

    @Test
    void explainsADeniedAccess() {
        answer(403, "");

        assertThatThrownBy(() -> client.spaceId("SHOP"))
                .hasMessage("Confluence denied access (HTTP 403): the user cannot read or change this space or page.");
    }

    @Test
    void explainsAVersionConflict() {
        answer(409, "");

        assertThatThrownBy(() -> client.update(new Page("8", "T", 1, ""), "T", "<p/>", "m"))
                .hasMessage("Confluence reported a conflict (HTTP 409): the page changed during the publication."
                        + " Run it again.");
    }

    @Test
    void failsClearlyOnAnAnswerItCannotRead() {
        answer(200, "<html>Maintenance</html>");

        assertThatThrownBy(() -> client.spaceId("SHOP"))
                .isInstanceOf(ConfluenceException.class)
                .hasMessageStartingWith("Confluence sent an answer StepDoc cannot read to GET /spaces?keys=SHOP:");
    }

    @Test
    void failsClearlyWhenTheAnswerHasNoResults() {
        answer(200, "{\"size\":0}");

        assertThatThrownBy(() -> client.spaceId("SHOP"))
                .hasMessage("Confluence sent an unexpected answer: no 'results' list");
    }

    @Test
    void failsClearlyWhenConfluenceCannotBeReached() {
        server.stop(0);

        assertThatThrownBy(() -> client.spaceId("SHOP"))
                .isInstanceOf(ConfluenceException.class)
                .hasMessageStartingWith("Cannot reach Confluence at http://127.0.0.1:");
    }

    private void answer(int status, String body) {
        answers.add(new Answer(status, body, ""));
    }

    private void handle(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        requests.add(new Request(exchange.getRequestMethod(), exchange.getRequestURI().toString(),
                exchange.getRequestHeaders().getFirst("Authorization"), body));
        Answer answer = answers.isEmpty() ? new Answer(500, "no answer prepared", "") : answers.removeFirst();
        if (!answer.retryAfter().isEmpty()) {
            exchange.getResponseHeaders().add("Retry-After", answer.retryAfter());
        }
        byte[] bytes = answer.body().getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(answer.status(), bytes.length == 0 ? -1 : bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
