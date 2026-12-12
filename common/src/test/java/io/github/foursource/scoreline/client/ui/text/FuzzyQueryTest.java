package io.github.foursource.scoreline.client.ui.text;

import static io.github.foursource.scoreline.client.ui.text.FuzzyQuery.CONSECUTIVE;
import static io.github.foursource.scoreline.client.ui.text.FuzzyQuery.GAP;
import static io.github.foursource.scoreline.client.ui.text.FuzzyQuery.MATCH;
import static io.github.foursource.scoreline.client.ui.text.FuzzyQuery.NO_MATCH;
import static io.github.foursource.scoreline.client.ui.text.FuzzyQuery.WORD_START;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;

/**
 * Scores and ranking of the fuzzy search, with the expected values written out from the scoring constants.
 */
public class FuzzyQueryTest {
    /** The ID of the stat "Diamond Ore: Times Mined", whose parts are separated by {@code .}, {@code :} and {@code _}. */
    private static final String DIAMOND_ORE_ID = "minecraft.mined:minecraft.diamond_ore";

    /**
     * Scores one thing for a query.
     *
     * @param query the typed search
     * @param fields the texts that describe the thing
     * @return the thing's score, as {@link FuzzyQuery#score} returns it
     */
    private static int score(String query, String... fields) {
        return FuzzyQuery.of(query).score(SearchFields.of(List.of(fields)));
    }

    /**
     * The search fields of an item that is described by one text, as the ranking tests use.
     *
     * @param item the item's only text
     * @return the item's search fields
     */
    private static SearchFields fieldsOf(String item) {
        return SearchFields.of(List.of(item));
    }

    /**
     * Bug: a letter not counted, or the word start or consecutive bonus missing
     */
    @Test
    void t456_scoresLettersWordStartAndConsecutive() {
        assertEquals(3 * MATCH + WORD_START + 2 * CONSECUTIVE, score("dia", "Diamond Ore"));
    }

    /**
     * Bug: letters matched out of order; a gap not charged; a long gap turning a match into no match, or a negative score not counted as 0
     */
    @Test
    void t457_chargesGapsAndKeepsLetterOrder() {
        assertEquals((MATCH + WORD_START) + (MATCH - 2 * GAP) + (MATCH - 2 * GAP), score("dmd", "Diamond"), "dmd");
        assertEquals(MATCH + (MATCH - 2 * GAP), score("md", "Diamond"), "md");
        assertEquals(NO_MATCH, score("xyz", "Diamond"), "xyz");
        assertEquals(NO_MATCH, score("dm", "Mad"), "dm in Mad");
        // Unclamped this is 16 + 8 + 16 - 50 = -10, so the clamp to 0 is what keeps the match
        assertEquals(0, score("ab", "a" + "x".repeat(50) + "b"), "long gap");
    }

    /**
     * Bug: greedy first-occurrence matching
     */
    @Test
    void t458_findsTheBestAlignmentNotTheFirst() {
        assertEquals((MATCH + WORD_START) + (MATCH + CONSECUTIVE) + (MATCH + CONSECUTIVE), score("ore", "Diamond Ore"));
    }

    /**
     * Bug: word order mattering; one unmatched word ignored
     */
    @Test
    void t459_sumsEveryWordInAnyOrder() {
        int expected = (7 * MATCH + WORD_START + 6 * CONSECUTIVE) + (5 * MATCH + WORD_START + 4 * CONSECUTIVE);
        assertEquals(expected, score("mined diamond", "Diamond Ore", "Times Mined", DIAMOND_ORE_ID), "mined diamond");
        assertEquals(expected, score("diamond mined", "Diamond Ore", "Times Mined", DIAMOND_ORE_ID), "diamond mined");
        assertEquals(NO_MATCH, score("mined zzz", "Diamond Ore", "Times Mined", DIAMOND_ORE_ID), "mined zzz");
    }

    /**
     * Bug: case or accents breaking a match
     */
    @Test
    void t460_foldsCaseAndAccents() {
        int expected = 6 * MATCH + WORD_START + 5 * CONSECUTIVE;
        assertEquals(expected, score("WÜRFEL", "wurfel"), "query folded");
        assertEquals(expected, score("wurfel", "Würfel"), "field folded");
    }

    /**
     * Bug: separators not starting words; an ID unfindable without its {@code _}
     */
    @Test
    void t461_separatorsStartWords() {
        assertEquals((MATCH + WORD_START) + (MATCH + CONSECUTIVE) + (MATCH + CONSECUTIVE), score("ore", DIAMOND_ORE_ID), "ore");
        assertNotEquals(NO_MATCH, score("diamondore", DIAMOND_ORE_ID), "diamondore");
    }

    /**
     * Bug: an empty search field hiding everything
     */
    @Test
    void t462_emptyQueryMatchesEverything() {
        FuzzyQuery empty = FuzzyQuery.of("  ");
        assertTrue(empty.isEmpty(), "isEmpty");
        assertFalse(FuzzyQuery.of(" dia ").isEmpty(), "a query with a word");
        assertEquals(0, empty.score(SearchFields.of(List.of("Diamond Ore"))), "score");
        List<String> items = List.of("Stone", "Dirt", "Cobblestone");
        assertEquals(items, FuzzyQuery.rank(items, empty, FuzzyQueryTest::fieldsOf));
    }

    /**
     * Bug: non-matches kept, worse matches first, or ties reordered
     */
    @Test
    void t463_ranksBestFirstAndKeepsTies() {
        List<String> items = List.of("Stone", "Cobblestone", "Dirt", "Stone Bricks");
        FuzzyQuery query = FuzzyQuery.of("st");
        assertEquals(MATCH + WORD_START + MATCH + CONSECUTIVE, query.score(SearchFields.of(List.of("Stone Bricks"))), "Stone Bricks");
        assertEquals(MATCH + MATCH + CONSECUTIVE, query.score(SearchFields.of(List.of("Cobblestone"))), "Cobblestone");

        assertEquals(List.of("Stone", "Stone Bricks", "Cobblestone"), FuzzyQuery.rank(items, query, FuzzyQueryTest::fieldsOf));
    }

    /**
     * Bug: digits taken as separators; the default locale's lower case (Turkish dotless i); only the first or the last matching field scored
     */
    @Test
    void t534_digitsLocaleAndBestField() {
        assertEquals(MATCH, score("x", "4x"), "digit before x");

        Locale saved = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr"));
            assertEquals(5 * MATCH + WORD_START + 4 * CONSECUTIVE, score("TIMES", "times"), "default locale tr");
        }
        finally {
            Locale.setDefault(saved);
        }

        int bestField = (MATCH + WORD_START) + 2 * (MATCH + CONSECUTIVE);
        assertEquals(bestField, score("ore", "xoxrxe", "Ore"), "best field last");
        assertEquals(bestField, score("ore", "Ore", "xoxrxe"), "best field first");
    }

    /**
     * Bug: a space that is not ASCII (the ideographic space that Chinese and Japanese input methods type, the em space) kept inside a word, so the query never matches
     */
    @Test
    void t535_splitsAtUnicodeSpaces() {
        int expected = 2 * (3 * MATCH + WORD_START + 2 * CONSECUTIVE);
        assertEquals(expected, score("dia ore", "Diamond Ore"), "ASCII space");
        assertEquals(expected, score("dia\u3000ore", "Diamond Ore"), "ideographic space");
        assertEquals(expected, score("dia\u2003ore", "Diamond Ore"), "em space");
        assertTrue(FuzzyQuery.of("\u3000").isEmpty(), "only an ideographic space");
    }

    /**
     * Bug: a name match tying with the same words in another thing's description, so list order puts the named thing second; a weight ignored or added instead of multiplied; a weight list that does
     * not fit the texts accepted silently
     */
    @Test
    void t544_weightsMultiplyAFieldsScore() {
        SearchFields burst = SearchFields.of(List.of("Request burst", "How many requests a player may send in a row before the refresh interval limits them."), List.of(3, 1));
        SearchFields refresh = SearchFields.of(List.of("Refresh interval", "How often players' stats are refreshed while they hold TAB."), List.of(3, 1));
        List<SearchFields> items = List.of(burst, refresh);
        assertEquals(List.of(refresh, burst), FuzzyQuery.rank(items, FuzzyQuery.of("refresh interval"), item -> item));

        assertEquals(2 * ((MATCH + WORD_START) + 2 * (MATCH + CONSECUTIVE)), FuzzyQuery.of("ore").score(SearchFields.of(List.of("Ore"), List.of(2))));
        assertThrows(IllegalArgumentException.class, () -> SearchFields.of(List.of("a", "b"), List.of(1)));
        assertThrows(IllegalArgumentException.class, () -> SearchFields.of(List.of("a"), List.of(0)));
    }

    /**
     * Bug: scores in ranked order, or non-matches left out, so they belong to the wrong things
     */
    @Test
    void t580_scoresKeepTheListsOrder() {
        List<String> items = List.of("Cobblestone", "Dirt", "Stone");

        assertArrayEquals(new int[] { MATCH + MATCH + CONSECUTIVE, FuzzyQuery.NO_MATCH, MATCH + WORD_START + MATCH + CONSECUTIVE },
                FuzzyQuery.scores(items, FuzzyQuery.of("st"), FuzzyQueryTest::fieldsOf));
    }
}
