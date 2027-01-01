package com.nextresultai.comment.domain;

import static com.nextresultai.comment.TestComments.FAN;
import static com.nextresultai.comment.TestComments.MATCH;
import static com.nextresultai.comment.TestComments.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class NewCommentTest {

    @Test
    void removesTheSpacesAroundTheText() {
        assertThat(newComment("  \n What a goal! \t").text()).isEqualTo("What a goal!");
    }

    @Test
    void keepsHtmlAsPlainText() {
        assertThat(newComment("<b>2 > 1</b>").text()).isEqualTo("<b>2 > 1</b>");
    }

    @Test
    void keepsLinesAndTabs() {
        assertThat(newComment("one\r\ntwo\tthree").text()).isEqualTo("one\r\ntwo\tthree");
    }

    @Test
    void countsTheLengthAfterTheTrim() {
        assertThat(newComment(" " + "a".repeat(500) + " ").text()).hasSize(500);
    }

    @Test
    void countsAnEmojiAsOneCharacter() {
        String text = "⚽".repeat(250) + "🏀".repeat(250);

        assertThat(newComment(text).text()).isEqualTo(text);
    }

    @Test
    void rejectsMoreThan500Characters() {
        assertThatExceptionOfType(InvalidInputException.class)
                .isThrownBy(() -> newComment("a".repeat(501)))
                .withMessage("'text' must have 1 to 500 characters, but had 501");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\n\t"})
    void rejectsAnEmptyText(String text) {
        assertThatExceptionOfType(InvalidInputException.class).isThrownBy(() -> newComment(text));
    }

    /** PostgreSQL would refuse the first and the last one, and the answer would be a 500. */
    @Test
    void rejectsControlCharactersAndHalfEmojis() {
        for (char character : new char[] {0x00, 0x1b, 0xd83c}) {
            assertThatExceptionOfType(InvalidInputException.class)
                    .isThrownBy(() -> newComment("a" + character + "b"));
        }
    }

    private static NewComment newComment(String text) {
        return new NewComment(MATCH, FAN, text, NOW);
    }
}
