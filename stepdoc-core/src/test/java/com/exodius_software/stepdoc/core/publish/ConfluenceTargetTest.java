package com.exodius_software.stepdoc.core.publish;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;

import org.junit.jupiter.api.Test;

class ConfluenceTargetTest {

    @Test
    void refusesAPlainHttpSiteSinceTheTokenWouldTravelInClear() {
        assertThatThrownBy(() -> new ConfluenceTarget(ConfluenceTarget.Type.CLOUD, URI.create("http://bookshop.atlassian.net/wiki"),
                "SHOP", "Bookshop steps", "", ""))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("confluence baseUrl must be an https URL, such as https://bookshop.atlassian.net/wiki"
                        + " (http is only accepted for localhost), but was 'http://bookshop.atlassian.net/wiki'");
    }

    @Test
    void acceptsPlainHttpToThisMachineForALocalTestSite() {
        ConfluenceTarget local = new ConfluenceTarget(ConfluenceTarget.Type.DATA_CENTER,
                URI.create("http://localhost:8090"), "SHOP", "Bookshop steps", "", "");

        assertThat(local.baseUrl()).isEqualTo(URI.create("http://localhost:8090"));
        assertThatThrownBy(() -> new ConfluenceTarget(ConfluenceTarget.Type.DATA_CENTER,
                URI.create("http://localhost.bookshop.test"), "SHOP", "Bookshop steps", "", ""))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void requiresASpaceAndATitle() {
        URI site = URI.create("https://bookshop.atlassian.net/wiki");

        assertThatThrownBy(() -> new ConfluenceTarget(ConfluenceTarget.Type.CLOUD, site, " ", "Bookshop steps", "", ""))
                .hasMessage("confluence spaceKey is required");
        assertThatThrownBy(() -> new ConfluenceTarget(ConfluenceTarget.Type.CLOUD, site, "SHOP", null, "", ""))
                .hasMessage("confluence title is required");
    }

    @Test
    void dropsTheFinalSlashOfTheSite() {
        ConfluenceTarget target = new ConfluenceTarget(ConfluenceTarget.Type.CLOUD, URI.create("https://bookshop.atlassian.net/wiki/"),
                " SHOP ", "Bookshop steps", "", "");

        assertThat(target.baseUrl()).isEqualTo(URI.create("https://bookshop.atlassian.net/wiki"));
        assertThat(target.spaceKey()).isEqualTo("SHOP");
    }

    @Test
    void readsTheTypeAsWrittenInSettings() {
        assertThat(ConfluenceTarget.Type.fromName("data-center")).isEqualTo(ConfluenceTarget.Type.DATA_CENTER);
        assertThatThrownBy(() -> ConfluenceTarget.Type.fromName("server"))
                .hasMessage("Unknown confluence type 'server', expected one of: cloud, data-center");
    }

    @Test
    void confluenceCloudNeedsTheEmailAlongWithTheToken() {
        ConfluenceTarget cloud = new ConfluenceTarget(ConfluenceTarget.Type.CLOUD,
                URI.create("https://bookshop.atlassian.net/wiki"), "SHOP", "Bookshop steps", "", "");

        assertThatThrownBy(() -> ConfluencePublisher.connectingTo(cloud, new ConfluenceCredentials("", "token")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Confluence Cloud needs the email of the account along with its API token");
    }

    @Test
    void credentialsNeverShowTheToken() {
        ConfluenceCredentials credentials = new ConfluenceCredentials("ana@bookshop.test", "s3cret-token");

        assertThat(credentials.toString()).isEqualTo("ConfluenceCredentials[user=ana@bookshop.test, token=***]");
        assertThatThrownBy(() -> new ConfluenceCredentials("ana@bookshop.test", ""))
                .hasMessage("Confluence credentials need a token");
    }
}
