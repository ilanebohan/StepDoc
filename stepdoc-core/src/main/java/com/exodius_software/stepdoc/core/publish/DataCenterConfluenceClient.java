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

/**
 * {@link ConfluenceClient} over the REST API v1 of Confluence Data Center and Server, the
 * Confluence a company hosts itself. That API names spaces by key, so the key is the space id.
 */
final class DataCenterConfluenceClient implements ConfluenceClient {

    private final ConfluenceHttp http;

    /** @param baseUrl the Confluence site, context path included, without a final slash */
    DataCenterConfluenceClient(URI baseUrl, ConfluenceCredentials credentials, ConfluenceHttp.Sleeper sleeper) {
        this.http = new ConfluenceHttp(URI.create(baseUrl + "/rest/api"), credentials, sleeper);
    }

    @Override
    public Optional<String> spaceId(String spaceKey) throws ConfluenceException {
        return http.get("/space/" + encode(spaceKey)).map(space -> text(space, "key"));
    }

    @Override
    public List<Page> pagesTitled(String spaceKey, String title) throws ConfluenceException {
        Map<String, Object> answer = http.get("/content?type=page&spaceKey=" + encode(spaceKey) + "&title="
                + encode(title) + "&status=current&expand=version&limit=25").orElseThrow();
        List<Page> pages = new ArrayList<>();
        for (Object page : list(answer, "results")) {
            pages.add(page(object(page)));
        }
        return pages;
    }

    @Override
    public Optional<Page> page(String pageId) throws ConfluenceException {
        return http.get("/content/" + encode(pageId) + "?expand=version").map(DataCenterConfluenceClient::page);
    }

    @Override
    public Page create(String spaceKey, String parentId, String title, String storageBody)
            throws ConfluenceException {
        String ancestors = parentId.isEmpty() ? "" : ",\"ancestors\":[{\"id\":" + Json.quote(parentId) + "}]";
        String json = "{\"type\":\"page\",\"title\":" + Json.quote(title) + ",\"space\":{\"key\":"
                + Json.quote(spaceKey) + "}" + ancestors + ",\"body\":{\"storage\":" + storageBody(storageBody) + "}}";
        return page(http.send("POST", "/content", json));
    }

    @Override
    public Page update(Page page, String title, String storageBody, String versionMessage) throws ConfluenceException {
        String json = "{\"id\":" + Json.quote(page.id()) + ",\"type\":\"page\",\"title\":" + Json.quote(title)
                + ",\"body\":{\"storage\":" + storageBody(storageBody) + "},\"version\":{\"number\":"
                + (page.version() + 1) + ",\"message\":" + Json.quote(versionMessage) + "}}";
        return page(http.send("PUT", "/content/" + encode(page.id()), json));
    }

    @Override
    public Optional<Property> property(String pageId, String key) throws ConfluenceException {
        Optional<Map<String, Object>> property = http.get("/content/" + encode(pageId) + "/property/" + encode(key));
        if (property.isEmpty()) {
            return Optional.empty();
        }
        Object value = property.get().get("value");
        return Optional.of(new Property(text(property.get(), "id"), value instanceof String string ? string : "",
                versionNumber(property.get())));
    }

    @Override
    public void saveProperty(String pageId, String key, String value, Optional<Property> existing)
            throws ConfluenceException {
        String path = "/content/" + encode(pageId) + "/property";
        String json = "{\"key\":" + Json.quote(key) + ",\"value\":" + Json.quote(value);
        if (existing.isPresent()) {
            http.send("PUT", path + "/" + encode(key),
                    json + ",\"version\":{\"number\":" + (existing.get().version() + 1) + "}}");
        } else {
            http.send("POST", path, json + "}");
        }
    }

    private static Page page(Map<String, Object> page) {
        return new Page(text(page, "id"), text(page, "title"), versionNumber(page), webUi(page));
    }
}
