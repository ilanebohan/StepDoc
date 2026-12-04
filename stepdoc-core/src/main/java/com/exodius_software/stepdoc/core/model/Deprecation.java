package com.exodius_software.stepdoc.core.model;

import java.util.Objects;

/**
 * Why a step should no longer be used, read from {@code @Deprecated} or from a Javadoc
 * {@code @deprecated} tag on its method or class.
 *
 * @param reason     text of the {@code @deprecated} tag, empty when there is none
 * @param since      {@code since} of {@code @Deprecated}, empty when not given
 * @param forRemoval {@code forRemoval} of {@code @Deprecated}
 */
public record Deprecation(String reason, String since, boolean forRemoval) {

    public Deprecation {
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(since, "since");
    }
}
