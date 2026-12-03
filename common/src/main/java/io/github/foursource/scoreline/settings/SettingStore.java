package io.github.foursource.scoreline.settings;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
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
 * A bad value is corrected with a warning. A file that cannot be read keeps every setting at its default and is never written, so the admin's text survives until they fix or delete it. Keys this
 * version does not know are kept and written back, so a newer version's settings survive a downgrade.
 * <p>
 * {@link #get} is safe from any thread; {@link #set} and {@link #save} are called on one thread per store.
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
     * A missing file is written at once, with its parent folders. A file that cannot be read (an I/O error, malformed JSON, an empty file, or a top level that is not an object) gives one warning
     * naming it. An existing file is never written here. Never throws for a bad file.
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
        // notExists, not !exists: a file whose existence cannot be checked is treated as unreadable below instead of being overwritten
        if (Files.notExists(file)) {
            isFileReadable = true;
            SettingStore store = new SettingStore(file, settings, warn, values, unknownKeys, isFileReadable);
            // A failed write already warned; the defaults still apply
            store.save();
            return store;
        }
        else {
            Consumer<String> fileWarn = message -> warn.accept(file + ": " + message);
            Optional<JsonObject> object = readObject(file, fileWarn);
            if (object.isPresent()) {
                isFileReadable = true;
                JsonObject configs = object.get();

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

        return new SettingStore(file, settings, warn, values, unknownKeys, isFileReadable);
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
     * Stores the allowed value nearest to {@code value}, in memory only; {@link #save} writes it.
     *
     * @param setting one of the settings given to {@link #load}
     * @param value the new value
     * @param <T> the type of the setting's value
     * @return whether the stored value changed
     * @throws IllegalArgumentException if the setting was not given to {@link #load}
     */
    public <T> boolean set(Setting<T> setting, T value) {
        // Checked first, so an unknown setting is not added beside the file's settings
        if (!values.containsKey(setting)) {
            throw new IllegalArgumentException("Unknown setting");
        }
        T normalized = setting.normalize(value);
        Object previous = values.put(setting, normalized);
        return !normalized.equals(previous);
    }

    /**
     * Writes every setting in definition order, then the unknown keys, pretty-printed.
     * <p>
     * Writes a temporary file beside the target and moves it over the target, so a crash leaves the old file or the new one, never half of one. Where the file system cannot move atomically, it moves
     * without that guarantee. The values in memory stay whatever happens.
     *
     * @return whether the file was written; {@code false}, with a warning, after an I/O error or after a load that could not read the file
     */
    public boolean save() {
        if (!isFileReadable) {
            warn.accept("File " + file + " is not readable and therefore can not be written");
            return false;
        }

        // JsonObject keeps insertion order: the known settings first, then the unknown keys
        JsonObject json = new JsonObject();
        for (Setting<?> setting : settings.settings()) {
            json.add(setting.key(), writeValue(setting));
        }
        for (Map.Entry<String, JsonElement> entry : unknownKeys.entrySet()) {
            json.add(entry.getKey(), entry.getValue());
        }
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
