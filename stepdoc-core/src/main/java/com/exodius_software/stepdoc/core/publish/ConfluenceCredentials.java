package com.exodius_software.stepdoc.core.publish;

/**
 * An Atlassian account and one of its API tokens. {@link #toString()} never shows the token,
 * so it cannot end up in a log by accident.
 *
 * @param user  the email address of the account
 * @param token an API token of that account
 */
public record ConfluenceCredentials(String user, String token) {

    public ConfluenceCredentials {
        if (user == null || user.isBlank() || token == null || token.isBlank()) {
            throw new IllegalArgumentException("Confluence credentials need both a user and an API token");
        }
        user = user.trim();
        token = token.trim();
    }

    @Override
    public String toString() {
        return "ConfluenceCredentials[user=" + user + ", token=***]";
    }
}
