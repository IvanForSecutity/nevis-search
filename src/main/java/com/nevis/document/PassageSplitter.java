package com.nevis.document;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits text into short passages. The embedding model could read about four times more at once, but in longer
 * passages a single relevant sentence gets lost. The README has the comparison.
 */
final class PassageSplitter {

    static final int MAX_LENGTH = 500;

    private PassageSplitter() {
    }

    /** Always returns at least one passage, so that every document can be found by its title. */
    static List<String> split(String text) {
        var passages = new ArrayList<String>();
        var rest = text.strip();
        while (rest.length() > MAX_LENGTH) {
            int end = findEnd(rest);
            passages.add(rest.substring(0, end).strip());
            rest = rest.substring(end).strip();
        }
        if (!rest.isEmpty() || passages.isEmpty()) {
            passages.add(rest);
        }
        return passages;
    }

    /** Prefers to end at a paragraph, then a line, a sentence or a word, unless that makes the passage too short. */
    private static int findEnd(String text) {
        for (var separator : List.of("\n\n", "\n", ". ", " ")) {
            int end = text.lastIndexOf(separator, MAX_LENGTH - separator.length());
            if (end >= MAX_LENGTH / 2) {
                return end + separator.length();
            }
        }
        // Don't cut a character that takes two chars, such as an emoji, in half.
        return Character.isHighSurrogate(text.charAt(MAX_LENGTH - 1)) ? MAX_LENGTH - 1 : MAX_LENGTH;
    }
}
