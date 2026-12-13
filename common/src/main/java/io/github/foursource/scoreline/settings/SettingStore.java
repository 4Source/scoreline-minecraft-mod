package io.github.foursource.scoreline.settings;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

/**
 * The values of one config file, a JSON object with one entry per setting.
 * <p>
 * A bad value is corrected with a warning, and the file is written at load whenever it differs from the values in use, so it always shows them. A file that cannot be read keeps every setting at its
 * default and is never written, so the admin's text survives until they fix or delete it. Keys this version does not know are kept and written back, so a newer version's settings survive a downgrade.
 * <p>
 * {@link #get} is safe from any thread; {@link #apply} is called on one thread per store.
 */
public final class SettingStore {
    /** The config file, read by {@link #load} and written by {@link #save}. */
    private final Path file;
    /** The settings of the file, in the order {@link #save} writes them. */
    private final SettingList settings;
    /** Receives each warning; the loader passes the log. */
    private final Consumer<String> warn;
    /** Concurrent, because the screen reads the server's values on the client thread. */
    private final Map<Setting<?>, Object> values;
    /** The file's keys that no setting has, in the order read, written back after the known ones. */
    private final JsonObject unknownKeys;
    /** False after a load that could not read the file, which must then not be overwritten. */
    private final boolean isFileReadable;

    /**
     * Creates a store from what {@link #load} found.
     *
     * @param file the config file
     * @param settings the settings of the file
     * @param warn receives each warning
     * @param values a value for each setting; copied
     * @param unknownKeys the file's keys that no setting has
     * @param isFileReadable whether {@link #save} may write the file
     */
    private SettingStore(Path file, SettingList settings, Consumer<String> warn, Map<Setting<?>, Object> values, JsonObject unknownKeys, boolean isFileReadable) {
        this.file = file;
        this.settings = settings;
        this.warn = warn;
        this.values = new ConcurrentHashMap<>(values);
        this.unknownKeys = unknownKeys;
        this.isFileReadable = isFileReadable;
    }

    /**
     * Loads a config file. Each setting takes its value from {@code file}, else from {@code defaultsFile}, else its own default.
     * <p>
     * The file is written at once, with its parent folders, when it differs from the values in use: when it is missing, lacks a key, or held a value that was corrected. A file that already holds
     * them, in any key order, is not written, so its formatting stays. A file that cannot be read (an I/O error, malformed JSON, an empty file, or a top level that is not an object) gives one warning
     * naming it and is never written. Never throws for a bad file.
     *
     * @param file the config file
     * @param defaultsFile the modpack's defaults for this file; only read. Missing is normal; unreadable gives one warning naming it and is skipped
     * @param settings the settings of this file
     * @param warn receives each warning, starting with the path of the file it is about
     * @return the store
     */
    public static SettingStore load(Path file, Path defaultsFile, SettingList settings, Consumer<String> warn) {
        // Every setting starts at the mod's default; the defaults file and then the config file replace what they hold
        Map<Setting<?>, Object> values = new HashMap<>();
        for (Setting<?> setting : settings.settings()) {
            values.put(setting, setting.defaultValue());
        }

        // A missing defaults file is normal, so it gives no warning
        if (Files.exists(defaultsFile)) {
            Consumer<String> defaultsWarn = message -> warn.accept(defaultsFile + ": " + message);
            Optional<JsonObject> object = readObject(defaultsFile, defaultsWarn);
            if (object.isPresent()) {
                JsonObject defaults = object.get();
                // Only known keys; the defaults file's unknown keys are not carried into the config file
                for (Setting<?> setting : settings.settings()) {
                    if (defaults.has(setting.key())) {
                        values.put(setting, setting.read(defaults.get(setting.key()), defaultsWarn));
                    }
                }
            }
        }

        boolean isFileReadable = false;
        JsonObject unknownKeys = new JsonObject();
        // The file as read; stays empty for a missing file, which therefore always differs from what the store writes
        JsonObject configs = new JsonObject();
        // notExists, not !exists: a file whose existence cannot be checked is treated as unreadable below instead of being overwritten
        if (Files.notExists(file)) {
            isFileReadable = true;
        }
        else {
            Consumer<String> fileWarn = message -> warn.accept(file + ": " + message);
            Optional<JsonObject> object = readObject(file, fileWarn);
            if (object.isPresent()) {
                isFileReadable = true;
                configs = object.get();

                Map<String, Setting<?>> byKey = new HashMap<>();
                for (Setting<?> setting : settings.settings()) {
                    byKey.put(setting.key(), setting);
                }

                // Gson keeps the last of a duplicate key, the admin's latest edit
                for (Map.Entry<String, JsonElement> entry : configs.entrySet()) {
                    Setting<?> setting = byKey.get(entry.getKey());
                    if (setting == null) {
                        // Kept, so a newer version's setting survives a downgrade
                        unknownKeys.add(entry.getKey(), entry.getValue());
                    }
                    else {
                        values.put(setting, setting.read(entry.getValue(), fileWarn));
                    }
                }
            }
        }

        SettingStore store = new SettingStore(file, settings, warn, values, unknownKeys, isFileReadable);
        // A missing key or a corrected value makes them differ; equals ignores the key order, so a file the admin arranged differently keeps its text
        if (isFileReadable && !configs.equals(store.toJson())) {
            // A failed write already warned; the values still apply
            store.save();
        }
        return store;
    }

    /**
     * The current value of a setting.
     *
     * @param setting one of the settings given to {@link #load}
     * @param <T> the type of the setting's value
     * @return the value, always an allowed one
     * @throws IllegalArgumentException if the setting was not given to {@link #load}
     */
    @SuppressWarnings("unchecked")
    public <T> T get(Setting<T> setting) {
        Object value = values.get(setting);
        // The map holds no nulls, so null means the setting was not loaded
        if (value == null) {
            throw new IllegalArgumentException("Unknown setting");
        }

        // Safe: load and set only store a setting's own value type
        return (T) value;
    }

    /**
     * Changes one setting and saves the file. Stores the nearest allowed value; if that differs from the current one, saves the file, and if the save fails, puts the old value back (the save's
     * warning names the file).
     *
     * @param setting one of this store's settings
     * @param value the new value
     * @param <T> the setting's value type
     * @return whether the value changed and was saved
     * @throws IllegalArgumentException if the setting was not given to {@link #load}
     */
    public <T> boolean apply(Setting<T> setting, T value) {
        T previous = get(setting);
        if (set(setting, value)) {
            if (save()) {
                return true;
            }
            else {
                // Not written, so not applied: the screen shows the old value again
                set(setting, previous);
            }
        }
        return false;
    }

    /**
     * Changes several settings of this file and saves it once, all or nothing. Stores the nearest allowed value of each; when at least one changed, saves the file, and if the save fails, puts every
     * previous value back (the save's warning names the file).
     *
     * @param changes each setting with its new value, which must be of the setting's type
     * @return the settings whose value changed and was saved, in the order of {@code changes}; empty when none changed or the save failed
     * @throws IllegalArgumentException if a setting was not given to {@link #load}; then nothing is stored
     */
    public Set<Setting<?>> apply(Map<Setting<?>, Object> changes) {
        for (Setting<?> setting : changes.keySet()) {
            if (!values.containsKey(setting)) {
                throw new IllegalArgumentException("Unknown setting: " + setting.key());
            }
        }

        Map<Setting<?>, Object> previous = new HashMap<>();
        Set<Setting<?>> changed = new LinkedHashSet<>();
        for (Entry<Setting<?>, Object> entry : changes.entrySet()) {
            Setting<?> setting = entry.getKey();
            Object value = entry.getValue();
            previous.put(setting, get(setting));

            if (setUnchecked(setting, value)) {
                changed.add(setting);
            }
        }

        if (!changed.isEmpty()) {
            if (!save()) {
                for (Setting<?> setting : changed) {
                    setUnchecked(setting, previous.get(setting));
                }
                return Set.of();
            }
        }

        return Collections.unmodifiableSet(changed);
    }

    /**
     * Stores the allowed value nearest to {@code value}, in memory only; {@link #save} writes it.
     *
     * @param setting one of the settings given to {@link #load}
     * @param value the new value
     * @param <T> the type of the setting's value
     * @return whether the stored value changed
     * @throws IllegalArgumentException if the setting was not given to {@link #load}
     */
    private <T> boolean set(Setting<T> setting, T value) {
        // Checked first, so an unknown setting is not added beside the file's settings
        if (!values.containsKey(setting)) {
            throw new IllegalArgumentException("Unknown setting: " + setting.key());
        }
        T normalized = setting.normalize(value);
        Object previous = values.put(setting, normalized);
        return !normalized.equals(previous);
    }

    /**
     * {@link #set} for a value whose type the map of {@link #apply(Map)} cannot express.
     *
     * @param setting one of this store's settings
     * @param value the new value, of the setting's type
     * @param <T> the setting's value type
     * @return whether the stored value changed
     */
    @SuppressWarnings("unchecked")
    private <T> boolean setUnchecked(Setting<T> setting, Object value) {
        // Safe: callers pass each setting a value of its own type
        return set(setting, (T) value);
    }

    /**
     * The file's content as {@link #save} writes it.
     *
     * @return the known settings with their current values in definition order, then the unknown keys in the order read
     */
    private JsonObject toJson() {
        // JsonObject keeps insertion order: the known settings first, then the unknown keys
        JsonObject json = new JsonObject();
        for (Setting<?> setting : settings.settings()) {
            json.add(setting.key(), writeValue(setting));
        }
        for (Map.Entry<String, JsonElement> entry : unknownKeys.entrySet()) {
            json.add(entry.getKey(), entry.getValue());
        }
        return json;
    }

    /**
     * Writes every setting in definition order, then the unknown keys, pretty-printed.
     * <p>
     * Writes a temporary file beside the target and moves it over the target, so a crash leaves the old file or the new one, never half of one. Where the file system cannot move atomically, it moves
     * without that guarantee. The values in memory stay whatever happens.
     *
     * @return whether the file was written; {@code false}, with a warning, after an I/O error or after a load that could not read the file
     */
    private boolean save() {
        if (!isFileReadable) {
            warn.accept("File " + file + " is not readable and therefore can not be written");
            return false;
        }

        JsonObject json = toJson();
        try {
            Files.createDirectories(file.getParent());
            // In the same folder, so the move stays on one file system and can be atomic
            Path temp = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
            try {
                Files.writeString(temp, new GsonBuilder().setPrettyPrinting().create().toJson(json));
                try {
                    Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                }
                catch (AtomicMoveNotSupportedException e) {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
                }
            }
            finally {
                // Removes the temporary file when writing or moving failed; after a move it is gone already
                Files.deleteIfExists(temp);
            }
            return true;
        }
        catch (IOException e) {
            warn.accept("Could not write " + file + ": " + e.getMessage());
            return false;
        }
    }

    /**
     * Reads a file's top-level object.
     *
     * @param path the file
     * @param warn receives one warning if the file cannot be read or holds no object
     * @return the object, or empty after an I/O error, malformed JSON, an empty file or a top level that is not an object
     */
    private static Optional<JsonObject> readObject(Path path, Consumer<String> warn) {
        try {
            JsonElement json = JsonParser.parseString(Files.readString(path));
            // An empty file parses to JsonNull, which lands here too
            if (json.isJsonObject()) {
                return Optional.of(json.getAsJsonObject());
            }
            warn.accept("File contains no JSON Object");
        }
        catch (IOException e) {
            warn.accept("Could not read " + path + ": " + e.getMessage());
        }
        catch (JsonParseException e) {
            warn.accept("Unable to parse the file: " + e.getMessage());
        }
        return Optional.empty();
    }

    /**
     * The file entry for a setting's current value.
     * <p>
     * A method of its own to capture the setting's type, which {@code Setting<?>} alone cannot pass to {@link Setting#write}.
     *
     * @param setting one of the settings given to {@link #load}
     * @param <T> the type of the setting's value
     * @return the entry
     */
    private <T> JsonElement writeValue(Setting<T> setting) {
        return setting.write(get(setting));
    }
}
