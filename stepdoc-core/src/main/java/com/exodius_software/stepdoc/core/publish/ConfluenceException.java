package com.exodius_software.stepdoc.core.publish;

import java.io.IOException;

/** Confluence could not be reached, refused a request, or the page cannot be published safely. */
public class ConfluenceException extends IOException {

    private static final long serialVersionUID = 1L;

    public ConfluenceException(String message) {
        super(message);
    }

    public ConfluenceException(String message, Throwable cause) {
        super(message, cause);
    }
}
