package com.exodius_software.stepdoc.core.publish;

import java.util.Objects;

/**
 * What a publication did.
 *
 * @param outcome what happened to the page
 * @param pageUrl address of the page in the browser
 */
public record PublishResult(Outcome outcome, String pageUrl) {

    /** What happened to the page. */
    public enum Outcome {
        /** The page did not exist and was created. */
        CREATED,
        /** The page existed and its content was replaced. */
        UPDATED,
        /** The page already held this content: nothing was sent, no version was added. */
        UP_TO_DATE
    }

    public PublishResult {
        Objects.requireNonNull(outcome, "outcome");
        Objects.requireNonNull(pageUrl, "pageUrl");
    }
}
