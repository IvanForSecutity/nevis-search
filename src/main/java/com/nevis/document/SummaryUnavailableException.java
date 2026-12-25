package com.nevis.document;

public class SummaryUnavailableException extends RuntimeException {

    public SummaryUnavailableException(Throwable cause) {
        super("Summaries are unavailable right now, try again later", cause);
    }
}
