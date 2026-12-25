package com.nevis.document;

/** Writes document summaries. The real one calls Claude, tests use a fake. */
public interface Summarizer {

    /** @throws SummaryUnavailableException if the summary can't be written right now */
    String summarize(String title, String content);
}
