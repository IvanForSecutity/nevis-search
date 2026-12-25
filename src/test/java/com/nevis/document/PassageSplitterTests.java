package com.nevis.document;

import static com.nevis.document.PassageSplitter.MAX_LENGTH;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PassageSplitterTests {

    @Test
    void keepsShortTextWhole() {
        assertThat(PassageSplitter.split(" One.\n\nTwo. ")).containsExactly("One.\n\nTwo.");
    }

    @Test
    void returnsOnePassageForTextWithoutVisibleCharacters() {
        assertThat(PassageSplitter.split("\u2003")).containsExactly("");
    }

    @Test
    void prefersToSplitBetweenParagraphs() {
        var first = "First sentence. ".repeat(20).strip();
        var second = "Second sentence. ".repeat(20).strip();

        assertThat(PassageSplitter.split(first + "\n\n" + second)).containsExactly(first, second);
    }

    @Test
    void splitsLongParagraphsBetweenSentences() {
        var text = "This is a sentence. ".repeat(200).strip();

        var passages = PassageSplitter.split(text);

        assertThat(passages).hasSizeGreaterThan(1)
                .allSatisfy(passage -> assertThat(passage).hasSizeLessThanOrEqualTo(MAX_LENGTH).endsWith("."));
        assertThat(String.join(" ", passages)).isEqualTo(text);
    }

    @Test
    void splitsTextWithoutSpacesAndKeepsEveryCharacter() {
        var text = "x" + "😀".repeat(MAX_LENGTH);

        var passages = PassageSplitter.split(text);

        assertThat(passages).allSatisfy(passage -> assertThat(passage).hasSizeLessThanOrEqualTo(MAX_LENGTH));
        assertThat(passages).noneMatch(passage -> Character.isLowSurrogate(passage.charAt(0)));
        assertThat(String.join("", passages)).isEqualTo(text);
    }
}
