package io.github.foursource.scoreline.client.ui.text;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * A typed search, split into words, that scores how well a thing described by a few texts matches it. A word matches a text when its letters appear in the text in order, with other letters allowed
 * between them; letters next to each other and letters that start a word score higher, skipped letters lower. Case and accents are ignored, so "wurfel" finds "Würfel". Both the settings screen and
 * the stat picker filter and sort their lists with it.
 */
public final class FuzzyQuery {
    /** The score of a thing in whose texts at least one word of the query is not found. */
    public static final int NO_MATCH = -1;
    /** Scored for each letter of a word found in a text. */
    public static final int MATCH = 16;
    /** Scored on top of {@link #MATCH} when the found letter starts a word of the text. */
    public static final int WORD_START = 8;
    /** Scored on top of {@link #MATCH} when the found letter comes right after the word's previous one. */
    public static final int CONSECUTIVE = 4;
    /** Charged for each letter of the text skipped between two found letters. */
    public static final int GAP = 1;
    /**
     * Marks a field position the current word letter cannot sit at. It is so far below any real score that sums built on it stay below every real score too, and so far above the smallest {@code int}
     * that they cannot overflow.
     */
    private static final int NONE = Integer.MIN_VALUE / 2;
    /** The accents and other marks that canonical decomposition splits off a letter. */
    private static final Pattern MARKS = Pattern.compile("\\p{M}");
    /** The query's words, folded; none is empty. */
    private final List<String> searchTerms;

    /**
     * Creates a query from words already split and folded; only {@link #of} calls it.
     *
     * @param searchTerms the folded words, none empty; an unmodifiable list, as the query keeps it
     */
    private FuzzyQuery(List<String> searchTerms) {
        this.searchTerms = searchTerms;
    }

    /**
     * Parses a typed search.
     *
     * @param query the text of the search field; split at whitespace into words, empty ones dropped
     * @return the query, empty when the text holds no word
     */
    public static FuzzyQuery of(String query) {
        List<String> searchTerms = new ArrayList<>();
        for (String term : query.split("(?U)\\s+")) {
            String folded = fold(term);
            if (!folded.isEmpty()) {
                searchTerms.add(folded);
            }
        }

        return new FuzzyQuery(List.copyOf(searchTerms));
    }

    /**
     * Tells whether the search field holds no word, for example to show the unfiltered list.
     *
     * @return whether the query has no word, so every thing matches it with score 0
     */
    public boolean isEmpty() {
        return searchTerms.isEmpty();
    }

    /**
     * Scores how well a thing matches the query.
     *
     * @param fields the texts that describe the thing; each word is matched against each text on its own, never across two
     * @return {@link #NO_MATCH} when a word is found in none of the texts, else the sum over the words of each word's best score in any text times that text's weight (at least 0); 0 for an empty
     * query
     */
    public int score(SearchFields fields) {
        return score(fields, new int[fields.longestLength()], new int[fields.longestLength()]);
    }

    /**
     * Scores how well a thing matches the query, with score rows the caller reuses for many things.
     *
     * @param fields the texts that describe the thing
     * @param previousRow a score row at least as long as {@code fields}' longest text; its contents are overwritten
     * @param currentRow a second such row
     * @return the score, as {@link #score(SearchFields)} describes it
     */
    private int score(SearchFields fields, int[] previousRow, int[] currentRow) {
        int total = 0;
        for (String term : searchTerms) {
            int best = NO_MATCH;
            List<String> texts = fields.texts();
            for (int i = 0; i < texts.size(); i++) {
                String field = texts.get(i);
                if (containsInOrder(term, field)) {
                    best = Math.max(best, wordScore(term, field, previousRow, currentRow) * fields.weights().get(i));
                }
            }
            if (best == NO_MATCH) {
                return NO_MATCH;
            }
            total += best;
        }
        return total;
    }

    /**
     * Scores every thing of a list, for a caller that needs the scores themselves.
     *
     * @param <T> the type of the things, for example a stat of the picker
     * @param items the things to score
     * @param query the search
     * @param fields the texts that describe a thing, as {@link #score(SearchFields)} takes them; best built once per thing, not per call
     * @return each thing's score, in the order of {@code items}; {@link #NO_MATCH} for one that does not match
     */
    public static <T> int[] scores(List<T> items, FuzzyQuery query, Function<T, SearchFields> fields) {
        SearchFields[] itemFields = new SearchFields[items.size()];
        int longestLength = 0;
        for (int i = 0; i < itemFields.length; i++) {
            itemFields[i] = fields.apply(items.get(i));
            longestLength = Math.max(longestLength, itemFields[i].longestLength());
        }
        // One pair of rows for every item, and each item scored once, not inside the comparator
        int[] previousRow = new int[longestLength];
        int[] currentRow = new int[longestLength];
        int[] scores = new int[itemFields.length];
        for (int i = 0; i < itemFields.length; i++) {
            scores[i] = query.score(itemFields[i], previousRow, currentRow);
        }
        return scores;
    }

    /**
     * Filters and sorts a list by a query.
     *
     * @param <T> the type of the things, for example a stat of the picker or a setting of the settings screen
     * @param items the things to search, in the order to keep among equal scores
     * @param query the search
     * @param fields the texts that describe a thing, as {@link #score(SearchFields)} takes them; best built once per thing, not per call
     * @return the items that match, best score first; equal scores keep their order in {@code items}, so an empty query returns every item in its order
     */
    public static <T> List<T> rank(List<T> items, FuzzyQuery query, Function<T, SearchFields> fields) {
        int[] scores = scores(items, query, fields);
        List<Integer> indices = new ArrayList<>(items.size());
        for (int i = 0; i < scores.length; i++) {
            if (scores[i] >= 0) {
                indices.add(i);
            }
        }
        // List.sort is stable, so equal scores keep the order of items
        indices.sort(Comparator.comparingInt(i -> -scores[i]));
        List<T> rankedItems = new ArrayList<>(items.size());
        for (int index : indices) {
            rankedItems.add(items.get(index));
        }
        return rankedItems;
    }

    /**
     * Brings a word or a text to the form both are compared in: lower case per code point, without the default locale, so a Turkish game folds {@code I} to {@code i} like every other; then accents
     * removed, so "Ü" becomes "u".
     *
     * @param text a word of the query or a text of a thing, which {@link SearchFields} folds
     * @return the folded text, possibly shorter than {@code text}, and empty when it held only marks
     */
    static String fold(String text) {
        StringBuilder builder = new StringBuilder(text.length());
        text.codePoints().forEach(c -> builder.appendCodePoint(Character.toLowerCase(c)));
        String normalized = Normalizer.normalize(builder.toString(), Normalizer.Form.NFD);
        return MARKS.matcher(normalized).replaceAll("");
    }

    /**
     * Tells whether the word's letters occur in the text in order, with any letters between them: one pass that spares most texts the dynamic programming of {@link #wordScore}.
     *
     * @param word a folded, non-empty word
     * @param field a folded text
     * @return whether every letter of {@code word} is found in {@code field} after the one before it
     */
    private static boolean containsInOrder(String word, String field) {
        int from = 0;
        for (int k = 0; k < word.length(); k++) {
            // indexOf gives -1 when the letter is missing, so from becomes 0
            from = field.indexOf(word.charAt(k), from) + 1;
            if (from == 0) {
                return false;
            }
        }
        return true;
    }

    /**
     * The best score of all ways to find the word's letters in the text in order, by dynamic programming over word and text: taking each letter's first occurrence would miss better alignments ("ore"
     * in "diamond ore" would take the "o" of "diamond"). Time grows with word length × text length. The word must be found in the text ({@link #containsInOrder}): positions no alignment reaches hold
     * sums built on {@link #NONE}, which stay below every real alignment, so they need no case of their own.
     *
     * @param word a folded, non-empty word that {@link #containsInOrder} finds in {@code field}
     * @param field a folded text
     * @param previousRow a score row at least as long as {@code field}; its contents are overwritten
     * @param currentRow a second such row
     * @return the score, at least 0, so a far-flung match still matches, below every closer one
     */
    private static int wordScore(String word, String field, int[] previousRow, int[] currentRow) {
        int length = field.length();
        // previousRow[i]: best score of the word's letters so far with the last one at i; currentRow[j] the same with one letter more
        for (int k = 0; k < word.length(); k++) {
            char letter = word.charAt(k);
            // best over i <= j - 2 of previousRow[i] - (j - i - 1) * GAP; each step moves every earlier letter one further away
            int gapped = NONE;
            for (int j = 0; j < length; j++) {
                gapped -= GAP;
                if (j >= 2) {
                    gapped = Math.max(gapped, previousRow[j - 2] - GAP);
                }
                if (field.charAt(j) != letter) {
                    currentRow[j] = NONE;
                    continue;
                }
                int bonus = MATCH + (isWordStart(field, j) ? WORD_START : 0);
                if (k == 0) {
                    currentRow[j] = bonus;
                    continue;
                }
                int fromPrevious = gapped;
                if (j >= 1) {
                    fromPrevious = Math.max(fromPrevious, previousRow[j - 1] + CONSECUTIVE);
                }
                currentRow[j] = bonus + fromPrevious;
            }
            int[] swap = previousRow;
            previousRow = currentRow;
            currentRow = swap;
        }
        int best = NONE;
        for (int j = 0; j < length; j++) {
            best = Math.max(best, previousRow[j]);
        }
        return Math.max(0, best);
    }

    /**
     * Tells whether a letter of a text starts a word, so it earns {@link #WORD_START}.
     *
     * @param field a folded text
     * @param index the position of the letter in {@code field}
     * @return whether the letter is the text's first, or follows a character that is neither letter nor digit, such as a space, {@code _}, {@code .} or {@code :}
     */
    private static boolean isWordStart(String field, int index) {
        return index == 0 || !Character.isLetterOrDigit(field.charAt(index - 1));
    }
}
