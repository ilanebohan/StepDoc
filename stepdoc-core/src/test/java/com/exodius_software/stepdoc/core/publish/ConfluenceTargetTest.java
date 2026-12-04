package com.exodius_software.stepdoc.core.publish;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;

import org.junit.jupiter.api.Test;

class ConfluenceTargetTest {

    @Test
    void refusesAPlainHttpSiteSinceTheTokenWouldTravelInClear() {
        assertThatThrownBy(() -> new ConfluenceTarget(URI.create("http://bookshop.atlassian.net/wiki"),
                "SHOP", "Bookshop steps", "", ""))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("confluence baseUrl must be an https URL, such as https://bookshop.atlassian.net/wiki,"
                        + " but was 'http://bookshop.atlassian.net/wiki'");
    }

    @Test
    void requiresASpaceAndATitle() {
        URI site = URI.create("https://bookshop.atlassian.net/wiki");

        assertThatThrownBy(() -> new ConfluenceTarget(site, " ", "Bookshop steps", "", ""))
                .hasMessage("confluence spaceKey is required");
        assertThatThrownBy(() -> new ConfluenceTarget(site, "SHOP", null, "", ""))
                .hasMessage("confluence title is required");
    }

    @Test
    void dropsTheFinalSlashOfTheSite() {
        ConfluenceTarget target = new ConfluenceTarget(URI.create("https://bookshop.atlassian.net/wiki/"),
                " SHOP ", "Bookshop steps", "", "");

        assertThat(target.baseUrl()).isEqualTo(URI.create("https://bookshop.atlassian.net/wiki"));
        assertThat(target.spaceKey()).isEqualTo("SHOP");
    }

    @Test
    void credentialsNeverShowTheToken() {
        ConfluenceCredentials credentials = new ConfluenceCredentials("ana@bookshop.test", "s3cret-token");

        assertThat(credentials.toString()).isEqualTo("ConfluenceCredentials[user=ana@bookshop.test, token=***]");
        assertThatThrownBy(() -> new ConfluenceCredentials("ana@bookshop.test", ""))
                .hasMessage("Confluence credentials need both a user and an API token");
    }
}
