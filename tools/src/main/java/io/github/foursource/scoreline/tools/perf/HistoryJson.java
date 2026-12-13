package io.github.foursource.scoreline.tools.perf;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.function.Function;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** What the files of the benchmarks' history share: the number of their format, their numbers and how broken ones are refused. */
final class HistoryJson {
    /** Read by the page's script as well, also by that of older docs versions: a new number means an old reader must not read the file. */
    static final int FORMAT = 1;

    private static final String FORMAT_KEY = "format";
    /** Far below the noise of a measurement. */
    private static final MathContext SIX_DIGITS = new MathContext(6);
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private HistoryJson() {}

    /** @return a new file with the format's number */
    static JsonObject create() {
        JsonObject root = new JsonObject();
        root.addProperty(FORMAT_KEY, FORMAT);
        return root;
    }

    /**
     * Reads a file.
     *
     * @param <T> what the file holds
     * @param json the file's text
     * @param reader turns the root object into the result
     * @return the result
     * @throws IllegalArgumentException if the text is no JSON object, has another format or lacks a field
     */
    static <T> T read(String json, Function<JsonObject, T> reader) {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            int format = root.get(FORMAT_KEY).getAsInt();
            if (format != FORMAT) {
                throw new IllegalArgumentException("the file has format " + format + ", this version reads " + FORMAT);
            }
            return reader.apply(root);
        }
        catch (RuntimeException e) {
            // Gson reports bad syntax and wrong structure as runtime exceptions of many kinds
            throw new IllegalArgumentException("the file cannot be read: " + e.getMessage(), e);
        }
    }

    /**
     * Writes a file.
     *
     * @param root the root object
     * @return the text, ending in a line break
     */
    static String write(JsonObject root) {
        return GSON.toJson(root) + "\n";
    }

    /**
     * Shortens a number for a file.
     *
     * @param value a finite number
     * @return the number with at most six significant digits, written without an exponent or needless zeros
     */
    static BigDecimal number(double value) {
        BigDecimal rounded = new BigDecimal(value, SIX_DIGITS).stripTrailingZeros();
        // A negative scale would be written as 1.23457E+6
        return rounded.setScale(Math.max(0, rounded.scale()));
    }
}
