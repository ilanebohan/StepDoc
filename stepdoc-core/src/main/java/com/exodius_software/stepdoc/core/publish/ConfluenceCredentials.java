package com.exodius_software.stepdoc.core.publish;

/**
 * How StepDoc signs in to Confluence. {@link #toString()} never shows the token, so it cannot end
 * up in a log by accident.
 *
 * @param user  Confluence Cloud: the email address of the account. Data Center: empty with a
 *              personal access token, or the user name with a password
 * @param token Confluence Cloud: an API token of the account. Data Center: a personal access
 *              token, or the password of {@code user}
 */
public record ConfluenceCredentials(String user, String token) {

    public ConfluenceCredentials {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Confluence credentials need a token");
        }
        user = user == null ? "" : user.trim();
        token = token.trim();
    }

    @Override
    public String toString() {
        return "ConfluenceCredentials[user=" + user + ", token=***]";
    }
}
