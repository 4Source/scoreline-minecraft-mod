package io.github.foursource.scoreline.client.ui.text;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The texts that describe one thing for {@link FuzzyQuery}, for a stat its translated name, its translated type, its ID and the names of its mods. They are folded once when built, so a list whose
 * texts stay the same costs no folding per key press; and since a query takes only this type, no caller can pass a text that is not folded.
 * <p>
 * Each text has a weight that multiplies a word's score in it, so a match in a name can rank above the same match in a description.
 */
public final class SearchFields {
    /** The folded texts, in the order given. */
    private final List<String> texts;
    /** Each text's weight, in the order of {@link #texts}. */
    private final List<Integer> weights;
    /** The length of the longest folded text, which the score rows must hold. */
    private final int longestLength;

    /**
     * Creates the fields from texts already folded; only {@link #of(List, List)} calls it.
     *
     * @param texts the folded texts; an unmodifiable list, as the fields keep it
     * @param weights each text's weight; an unmodifiable list, as the fields keep it
     * @param longestLength the length of the longest of them
     */
    private SearchFields(List<String> texts, List<Integer> weights, int longestLength) {
        this.texts = texts;
        this.weights = weights;
        this.longestLength = longestLength;
    }

    /**
     * Folds the texts that describe one thing, each with weight 1.
     *
     * @param texts the texts, each matched on its own; none is joined with another
     * @return the folded texts
     */
    public static SearchFields of(List<String> texts) {
        return of(texts, Collections.nCopies(texts.size(), 1));
    }

    /**
     * Folds the texts that describe one thing, each with its weight.
     *
     * @param texts the texts, each matched on its own; none is joined with another
     * @param weights each text's weight, at least 1: a word's score in the text is multiplied by it
     * @return the folded texts with their weights
     * @throws IllegalArgumentException if the lists differ in length or a weight is below 1
     */
    public static SearchFields of(List<String> texts, List<Integer> weights) {
        if (weights.size() != texts.size()) {
            throw new IllegalArgumentException(weights.size() + " weights for " + texts.size() + " texts");
        }
        for (int weight : weights) {
            if (weight < 1) {
                throw new IllegalArgumentException("Weight " + weight + " is below 1");
            }
        }
        List<String> folded = new ArrayList<>(texts.size());
        int longestLength = 0;
        for (String text : texts) {
            String foldedText = FuzzyQuery.fold(text);
            folded.add(foldedText);
            longestLength = Math.max(longestLength, foldedText.length());
        }
        return new SearchFields(List.copyOf(folded), List.copyOf(weights), longestLength);
    }

    /**
     * Gives the folded texts to the query that scores them.
     *
     * @return the folded texts, in the order given to {@link #of}
     */
    List<String> texts() {
        return texts;
    }

    /**
     * Gives the texts' weights to the query that scores them.
     *
     * @return each text's weight, in the order of {@link #texts()}
     */
    List<Integer> weights() {
        return weights;
    }

    /**
     * Tells how long the score rows must be for these texts.
     *
     * @return the length of the longest folded text
     */
    int longestLength() {
        return longestLength;
    }
}
