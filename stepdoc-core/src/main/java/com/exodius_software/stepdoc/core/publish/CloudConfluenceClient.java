package com.exodius_software.stepdoc.core.publish;

import static com.exodius_software.stepdoc.core.publish.ConfluenceHttp.encode;
import static com.exodius_software.stepdoc.core.publish.ConfluenceHttp.list;
import static com.exodius_software.stepdoc.core.publish.ConfluenceHttp.object;
import static com.exodius_software.stepdoc.core.publish.ConfluenceHttp.storageBody;
import static com.exodius_software.stepdoc.core.publish.ConfluenceHttp.text;
import static com.exodius_software.stepdoc.core.publish.ConfluenceHttp.versionNumber;
import static com.exodius_software.stepdoc.core.publish.ConfluenceHttp.webUi;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.exodius_software.stepdoc.core.util.Json;

/** {@link ConfluenceClient} over the REST API v2 of Confluence Cloud. */
final class CloudConfluenceClient implements ConfluenceClient {

    private final ConfluenceHttp http;

    /** @param baseUrl the Confluence site, {@code /wiki} included, without a final slash */
    CloudConfluenceClient(URI baseUrl, ConfluenceCredentials credentials, ConfluenceHttp.Sleeper sleeper) {
        this.http = new ConfluenceHttp(URI.create(baseUrl + "/api/v2"), credentials, sleeper);
    }

    @Override
    public Optional<String> spaceId(String spaceKey) throws ConfluenceException {
        List<Object> results = list(http.get("/spaces?keys=" + encode(spaceKey)).orElseThrow(), "results");
        return results.isEmpty() ? Optional.empty() : Optional.of(text(object(results.get(0)), "id"));
    }

    @Override
    public List<Page> pagesTitled(String spaceId, String title) throws ConfluenceException {
        Map<String, Object> answer = http.get("/pages?space-id=" + encode(spaceId) + "&title=" + encode(title)
                + "&status=current&limit=25").orElseThrow();
        List<Page> pages = new ArrayList<>();
        for (Object page : list(answer, "results")) {
            pages.add(page(object(page)));
        }
        return pages;
    }

    @Override
    public Optional<Page> page(String pageId) throws ConfluenceException {
        return http.get("/pages/" + encode(pageId)).map(CloudConfluenceClient::page);
    }

    @Override
    public Page create(String spaceId, String parentId, String title, String storageBody) throws ConfluenceException {
        String parent = parentId.isEmpty() ? "" : ",\"parentId\":" + Json.quote(parentId);
        String json = "{\"spaceId\":" + Json.quote(spaceId) + ",\"status\":\"current\",\"title\":" + Json.quote(title)
                + parent + ",\"body\":" + storageBody(storageBody) + "}";
        return page(http.send("POST", "/pages", json));
    }

    @Override
    public Page update(Page page, String title, String storageBody, String versionMessage) throws ConfluenceException {
        String json = "{\"id\":" + Json.quote(page.id()) + ",\"status\":\"current\",\"title\":" + Json.quote(title)
                + ",\"body\":" + storageBody(storageBody) + ",\"version\":{\"number\":" + (page.version() + 1)
                + ",\"message\":" + Json.quote(versionMessage) + "}}";
        return page(http.send("PUT", "/pages/" + encode(page.id()), json));
    }

    @Override
    public Optional<Property> property(String pageId, String key) throws ConfluenceException {
        List<Object> results = list(http.get("/pages/" + encode(pageId) + "/properties?key=" + encode(key))
                .orElseThrow(), "results");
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
            http.send("PUT", path + "/" + encode(existing.get().id()),
                    json + ",\"version\":{\"number\":" + (existing.get().version() + 1) + "}}");
        } else {
            http.send("POST", path, json + "}");
        }
    }

    private static Page page(Map<String, Object> page) {
        return new Page(text(page, "id"), text(page, "title"), versionNumber(page), webUi(page));
    }
}
