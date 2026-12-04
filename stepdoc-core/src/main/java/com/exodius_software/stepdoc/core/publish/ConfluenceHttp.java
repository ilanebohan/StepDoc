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
 * JSON over HTTP with a Confluence REST API, shared by the Cloud and Data Center clients.
 * Requests that hit a rate limit (429) or a server error (5xx) are sent again up to
 * {@value #MAX_RETRIES} times, waiting as long as {@code Retry-After} asks.
 */
final class ConfluenceHttp {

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

    /** @param apiUrl root of the REST API, without a final slash */
    ConfluenceHttp(URI apiUrl, ConfluenceCredentials credentials, Sleeper sleeper) {
        this.apiUrl = apiUrl;
        this.authorization = authorization(credentials);
        this.http = HttpClient.newBuilder().connectTimeout(TIMEOUT).followRedirects(HttpClient.Redirect.NEVER).build();
        this.sleeper = sleeper;
    }

    /** A personal access token alone is sent as a bearer token; a user and a secret, as basic authentication. */
    private static String authorization(ConfluenceCredentials credentials) {
        if (credentials.user().isEmpty()) {
            return "Bearer " + credentials.token();
        }
        String pair = credentials.user() + ":" + credentials.token();
        return "Basic " + Base64.getEncoder().encodeToString(pair.getBytes(StandardCharsets.UTF_8));
    }

    /** A GET whose 404 means "absent" rather than an error. */
    Optional<Map<String, Object>> get(String path) throws ConfluenceException {
        HttpResponse<String> response = exchange("GET", path, null);
        if (response.statusCode() == 404) {
            return Optional.empty();
        }
        return Optional.of(answer("GET", path, response));
    }

    Map<String, Object> send(String method, String path, String json) throws ConfluenceException {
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
    static Map<String, Object> object(Object value) throws ConfluenceException {
        if (!(value instanceof Map<?, ?> map)) {
            throw new ConfluenceException("Confluence sent an unexpected answer: a JSON object was expected");
        }
        Map<String, Object> object = new LinkedHashMap<>();
        map.forEach((name, member) -> object.put(String.valueOf(name), member));
        return object;
    }

    static List<Object> list(Map<String, Object> object, String member) throws ConfluenceException {
        if (object.get(member) instanceof List<?> list) {
            return new ArrayList<>(list);
        }
        throw new ConfluenceException("Confluence sent an unexpected answer: no '" + member + "' list");
    }

    static String text(Map<String, Object> object, String member) {
        return object.get(member) instanceof String string ? string : "";
    }

    static int versionNumber(Map<String, Object> content) {
        return content.get("version") instanceof Map<?, ?> version && version.get("number") instanceof Long number
                ? number.intValue()
                : 0;
    }

    static String webUi(Map<String, Object> content) {
        return content.get("_links") instanceof Map<?, ?> links && links.get("webui") instanceof String path
                ? path
                : "";
    }

    static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    static String storageBody(String storageBody) {
        return "{\"representation\":\"storage\",\"value\":" + Json.quote(storageBody) + "}";
    }
}
