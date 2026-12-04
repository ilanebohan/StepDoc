package com.exodius_software.stepdoc.core.publish;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.exodius_software.stepdoc.core.util.Json;

/**
 * {@link ConfluenceClient} over the REST API v2 of Confluence Cloud, with the HTTP client of
 * the JDK. Requests that hit a rate limit (429) or a server error (5xx) are sent again up to
 * {@value #MAX_RETRIES} times, waiting as long as {@code Retry-After} asks.
 */
final class HttpConfluenceClient implements ConfluenceClient {

    static final int MAX_RETRIES = 3;
    private static final Duration DEFAULT_WAIT = Duration.ofSeconds(2);
    private static final Duration MAX_WAIT = Duration.ofSeconds(30);
    private static final Duration TIMEOUT = Duration.ofSeconds(60);

    /** Waits between retries; replaced in tests so that they never sleep. */
    @FunctionalInterface
    interface Sleeper {
        void sleep(Duration duration) throws InterruptedException;
    }

    private final URI apiUrl;
    private final String authorization;
    private final HttpClient http;
    private final Sleeper sleeper;

    /** @param baseUrl the Confluence site, {@code /wiki} included, without a final slash */
    HttpConfluenceClient(URI baseUrl, ConfluenceCredentials credentials, Sleeper sleeper) {
        this.apiUrl = URI.create(baseUrl + "/api/v2");
        String pair = credentials.user() + ":" + credentials.token();
        this.authorization = "Basic " + Base64.getEncoder().encodeToString(pair.getBytes(StandardCharsets.UTF_8));
        this.http = HttpClient.newBuilder().connectTimeout(TIMEOUT).followRedirects(HttpClient.Redirect.NEVER).build();
        this.sleeper = sleeper;
    }

    @Override
    public Optional<String> spaceId(String spaceKey) throws ConfluenceException {
        List<Object> results = list(get("/spaces?keys=" + encode(spaceKey)).orElseThrow(), "results");
        return results.isEmpty() ? Optional.empty() : Optional.of(text(object(results.get(0)), "id"));
    }

    @Override
    public List<Page> pagesTitled(String spaceId, String title) throws ConfluenceException {
        Map<String, Object> answer = get("/pages?space-id=" + encode(spaceId) + "&title=" + encode(title)
                + "&status=current&limit=25").orElseThrow();
        List<Page> pages = new ArrayList<>();
        for (Object page : list(answer, "results")) {
            pages.add(page(object(page)));
        }
        return pages;
    }

    @Override
    public Optional<Page> page(String pageId) throws ConfluenceException {
        return get("/pages/" + encode(pageId)).map(HttpConfluenceClient::page);
    }

    @Override
    public Page create(String spaceId, String parentId, String title, String storageBody) throws ConfluenceException {
        String parent = parentId.isEmpty() ? "" : ",\"parentId\":" + Json.quote(parentId);
        String json = "{\"spaceId\":" + Json.quote(spaceId) + ",\"status\":\"current\",\"title\":" + Json.quote(title)
                + parent + "," + body(storageBody) + "}";
        return page(send("POST", "/pages", json));
    }

    @Override
    public Page update(Page page, String title, String storageBody, String versionMessage) throws ConfluenceException {
        String json = "{\"id\":" + Json.quote(page.id()) + ",\"status\":\"current\",\"title\":" + Json.quote(title)
                + "," + body(storageBody) + ",\"version\":{\"number\":" + (page.version() + 1)
                + ",\"message\":" + Json.quote(versionMessage) + "}}";
        return page(send("PUT", "/pages/" + encode(page.id()), json));
    }

    @Override
    public Optional<Property> property(String pageId, String key) throws ConfluenceException {
        List<Object> results = list(get("/pages/" + encode(pageId) + "/properties?key=" + encode(key)).orElseThrow(),
                "results");
        if (results.isEmpty()) {
            return Optional.empty();
        }
        Map<String, Object> property = object(results.get(0));
        Object value = property.get("value");
        return Optional.of(new Property(text(property, "id"), value instanceof String string ? string : "",
                versionNumber(property)));
    }

    @Override
    public void saveProperty(String pageId, String key, String value, Optional<Property> existing)
            throws ConfluenceException {
        String path = "/pages/" + encode(pageId) + "/properties";
        String json = "{\"key\":" + Json.quote(key) + ",\"value\":" + Json.quote(value);
        if (existing.isPresent()) {
            send("PUT", path + "/" + encode(existing.get().id()),
                    json + ",\"version\":{\"number\":" + (existing.get().version() + 1) + "}}");
        } else {
            send("POST", path, json + "}");
        }
    }

    private static String body(String storageBody) {
        return "\"body\":{\"representation\":\"storage\",\"value\":" + Json.quote(storageBody) + "}";
    }

    private static Page page(Map<String, Object> page) {
        Object links = page.get("_links");
        String webUi = links instanceof Map<?, ?> map && map.get("webui") instanceof String path ? path : "";
        return new Page(text(page, "id"), text(page, "title"), versionNumber(page), webUi);
    }

    private static int versionNumber(Map<String, Object> content) {
        return content.get("version") instanceof Map<?, ?> version && version.get("number") instanceof Long number
                ? number.intValue()
                : 0;
    }

    /** A GET whose 404 means "absent" rather than an error. */
    private Optional<Map<String, Object>> get(String path) throws ConfluenceException {
        HttpResponse<String> response = exchange("GET", path, null);
        if (response.statusCode() == 404) {
            return Optional.empty();
        }
        return Optional.of(answer("GET", path, response));
    }

    private Map<String, Object> send(String method, String path, String json) throws ConfluenceException {
        return answer(method, path, exchange(method, path, json));
    }

    private HttpResponse<String> exchange(String method, String path, String json) throws ConfluenceException {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(apiUrl + path))
                .timeout(TIMEOUT)
                .header("Authorization", authorization)
                .header("Accept", "application/json");
        if (json == null) {
            request.GET();
        } else {
            request.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8));
        }
        try {
            for (int attempt = 0; ; attempt++) {
                HttpResponse<String> response = http.send(request.build(),
                        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (!retryable(response.statusCode()) || attempt == MAX_RETRIES) {
                    return response;
                }
                sleeper.sleep(waitBeforeRetry(response.headers().firstValue("Retry-After")));
            }
        } catch (IOException e) {
            throw new ConfluenceException("Cannot reach Confluence at " + apiUrl + ": " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ConfluenceException("Interrupted while publishing to Confluence", e);
        }
    }

    private static boolean retryable(int status) {
        return status == 429 || status >= 500;
    }

    /**
     * The delay asked by {@code Retry-After} in seconds, kept between 0 and {@link #MAX_WAIT}.
     * Anything else (missing, an HTTP date, garbage) waits {@link #DEFAULT_WAIT}: not worth
     * parsing for a few seconds.
     */
    static Duration waitBeforeRetry(Optional<String> retryAfter) {
        if (retryAfter.isEmpty()) {
            return DEFAULT_WAIT;
        }
        long seconds;
        try {
            seconds = Long.parseLong(retryAfter.get().trim());
        } catch (NumberFormatException e) {
            return DEFAULT_WAIT;
        }
        return Duration.ofSeconds(Math.max(0, Math.min(seconds, MAX_WAIT.toSeconds())));
    }

    private static Map<String, Object> answer(String method, String path, HttpResponse<String> response)
            throws ConfluenceException {
        int status = response.statusCode();
        if (status >= 200 && status < 300) {
            try {
                return object(Json.parse(response.body()));
            } catch (IllegalArgumentException e) {
                throw new ConfluenceException("Confluence sent an answer StepDoc cannot read to " + method + " "
                        + path + ": " + e.getMessage(), e);
            }
        }
        throw new ConfluenceException(switch (status) {
            case 401 -> "Confluence refused the credentials (HTTP 401): check the user and the API token.";
            case 403 -> "Confluence denied access (HTTP 403): the user cannot read or change this space or page.";
            case 409 -> "Confluence reported a conflict (HTTP 409): the page changed during the publication."
                    + " Run it again.";
            default -> "Confluence answered HTTP " + status + " to " + method + " " + path + ": "
                    + excerpt(response.body());
        });
    }

    private static String excerpt(String body) {
        String line = body.replaceAll("\\s+", " ").trim();
        return line.length() <= 300 ? line : line.substring(0, 300) + "...";
    }

    /** A JSON object with string member names, copied so that no unchecked cast is needed. */
    private static Map<String, Object> object(Object value) throws ConfluenceException {
        if (!(value instanceof Map<?, ?> map)) {
            throw new ConfluenceException("Confluence sent an unexpected answer: a JSON object was expected");
        }
        Map<String, Object> object = new LinkedHashMap<>();
        map.forEach((name, member) -> object.put(String.valueOf(name), member));
        return object;
    }

    private static List<Object> list(Map<String, Object> object, String member) throws ConfluenceException {
        if (object.get(member) instanceof List<?> list) {
            return new ArrayList<>(list);
        }
        throw new ConfluenceException("Confluence sent an unexpected answer: no '" + member + "' list");
    }

    private static String text(Map<String, Object> object, String member) {
        return object.get(member) instanceof String string ? string : "";
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
