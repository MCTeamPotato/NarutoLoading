package me.kall.narutoloading.config.api;

import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.UnmodifiableView;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Properties;
import java.util.Set;

/**
 * Zero-dependency .properties configuration library with fluent chaining and two-way synchronization with System properties.
 *
 * <p>Uses only basic JDK 8 APIs (no lambda / stream / logging framework),
 * so it is safe to use during the Java Agent premain phase.</p>
 *
 * <pre>{@code
 * Config cfg = Config.builder()
 *         .file("config/app.properties")
 *         .prefix("app.")
 *         .defaultValue("port", 8080)
 *         .defaultValue("debug", false)
 *         .autoCreate(true)
 *         .build();
 *
 * int port = cfg.getInt("port");
 * cfg.set("debug", true).set("name", "demo").save();
 * }</pre>
 *
 * <h3>Read priority</h3>
 * When synchronization is enabled: System properties (e.g. -Dapp.port=1) &gt; config file &gt; defaults.
 * Call {@link Builder#fileOverridesSystem(boolean)} to let file values override existing System properties on load.
 *
 * <h3>Synchronization rules</h3>
 * <ul>
 *   <li>On load: every key from the file/defaults is written to System properties (key is prefix + key).</li>
 *   <li>On read: System properties take priority, so System.setProperty calls elsewhere take effect immediately.</li>
 *   <li>On set / remove: both internal storage and System properties are updated.</li>
 *   <li>save only writes internal storage and does not persist temporary -D overrides to the file.</li>
 * </ul>
 */
public final class Config {
    private final Path file;
    private final String prefix;
    private final boolean syncSystem;
    private final boolean fileOverridesSystem;
    private final boolean autoCreate;
    private final String header;
    private final Map<String, String> defaults;
    private final Map<String, String> values = new LinkedHashMap<>();

    private Config(@NotNull Builder builder) {
        this.file = builder.file;
        this.prefix = builder.prefix;
        this.syncSystem = builder.syncSystem;
        this.fileOverridesSystem = builder.fileOverridesSystem;
        this.autoCreate = builder.autoCreate;
        this.header = builder.header;
        this.defaults = new LinkedHashMap<>(builder.defaults);
    }

    /** Creates a new config builder. */
    @Contract(" -> new")
    public static @NotNull Builder builder() {
        return new Builder();
    }

    /**
     * Loads values from the config file, fills in missing defaults, and synchronizes System properties as configured.
     *
     * @return this config instance
     * @throws UncheckedIOException if reading the config file fails
     */
    public synchronized Config load() {
        boolean fileExisted = this.file != null && Files.isRegularFile(this.file);
        this.values.clear();

        if (fileExisted) {
            Properties p = new Properties();
            try (Reader r = Files.newBufferedReader(this.file, StandardCharsets.UTF_8)) {
                p.load(r);
            } catch (IOException e) {
                throw new UncheckedIOException("Failed to read config file: " + this.file, e);
            }
            List<String> keys = new ArrayList<>(p.stringPropertyNames());
            Collections.sort(keys);
            for (String k : keys) {
                this.values.put(k, p.getProperty(k));
            }
        }

        for (Map.Entry<String, String> e : this.defaults.entrySet()) {
            if (!this.values.containsKey(e.getKey())) {
                this.values.put(e.getKey(), e.getValue());
            }
        }

        if (this.syncSystem) {
            for (Map.Entry<String, String> e : this.values.entrySet()) {
                if (this.fileOverridesSystem || this.readSys(e.getKey()) == null) {
                    this.writeSys(e.getKey(), e.getValue());
                }
            }
        }

        return !fileExisted && this.autoCreate && this.file != null ? this.save() : this;
    }

    /**
     * Saves the internally stored values to the config file.
     *
     * @return this config instance
     * @throws IllegalStateException if no file path is configured
     * @throws UncheckedIOException if writing the config file fails
     */
    public synchronized Config save() {
        if (this.file == null) {
            throw new IllegalStateException("No file configured; use Builder.file(...)");
        }
        StringBuilder out = new StringBuilder();
        if (this.header != null && !this.header.isEmpty()) {
            for (String line : this.header.split("\\r?\\n", -1)) {
                out.append("# ").append(line).append('\n');
            }
        }
        for (Map.Entry<String, String> e : this.values.entrySet()) {
            out.append(encodeEntry(e.getKey(), e.getValue()));
        }

        Path abs = this.file.toAbsolutePath();
        Path tmp = null;
        try {
            Path parent = abs.getParent();
            Files.createDirectories(parent);
            tmp = Files.createTempFile(parent, ".config", ".tmp");
            Files.writeString(tmp, out.toString());
            try {
                Files.move(tmp, abs, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tmp, abs, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to write config file: " + this.file, e);
        } finally {
            if (tmp != null) {
                try {
                    Files.deleteIfExists(tmp);
                } catch (IOException ignored) {
                    // Failure to clean up the temp file does not affect the result
                }
            }
        }
        return this;
    }

    /** Escapes entries via Properties.store for full compatibility with the standard format; strips its timestamp comment line. */
    private static @NotNull String encodeEntry(String key, String value) {
        Properties tmp = new Properties();
        tmp.setProperty(key, value);
        StringWriter sw = new StringWriter();
        try {
            tmp.store(sw, null);
            BufferedReader br = new BufferedReader(new StringReader(sw.toString()));
            br.readLine(); // skip the "#<date>" line
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                if (!line.isEmpty()) {
                    sb.append(line).append('\n');
                }
            }
            return sb.toString();
        } catch (IOException e) {
            throw new UncheckedIOException(e); // StringWriter never actually throws
        }
    }

    // ------------------------------------------------------------------ Writes (fluent)

    /**
     * Sets a config value; objects are converted to strings via {@link String#valueOf(Object)}, and {@code null} removes the key.
     *
     * @param key   config key
     * @param value config value
     * @return this config instance
     * @throws IllegalArgumentException if the key is {@code null} or empty
     */
    public synchronized Config set(String key, Object value) {
        checkKey(key);
        if (value == null) {
            return this.remove(key);
        }
        String s = String.valueOf(value);
        this.values.put(key, s);
        if (this.syncSystem) {
            this.writeSys(key, s);
        }
        return this;
    }

    /**
     * Sets a config value only if the key is absent.
     *
     * @param key   config key
     * @param value config value
     * @return this config instance
     */
    public synchronized Config setIfAbsent(String key, Object value) {
        return this.has(key) ? this : this.set(key, value);
    }

    /**
     * Removes a config key and its corresponding System property.
     *
     * @param key config key
     * @return this config instance
     * @throws IllegalArgumentException if the key is {@code null} or empty
     */
    public synchronized Config remove(String key) {
        checkKey(key);
        this.values.remove(key);
        if (this.syncSystem) {
            try {
                System.clearProperty(this.prefix + key);
            } catch (SecurityException ignored) {
                // Ignore if permission is denied
            }
        }
        return this;
    }

    // ------------------------------------------------------------------ Reads

    /**
     * Checks whether the specified key exists in the config.
     *
     * @param key config key
     * @return {@code true} if the key exists
     */
    public synchronized boolean has(String key) {
        return this.getString(key) != null;
    }

    /**
     * Gets a string value; if System property synchronization is enabled, the corresponding System property takes priority.
     *
     * @param key config key
     * @return the config value, or {@code null} if absent
     */
    public synchronized String getString(String key) {
        checkKey(key);
        if (this.syncSystem) {
            String s = this.readSys(key);
            if (s != null) {
                return s;
            }
        }
        return this.values.get(key);
    }

    /**
     * Gets a string value, returning the given default when the value is absent.
     *
     * @param key config key
     * @param def default value when absent
     * @return the config value or the default
     */
    public String getString(String key, String def) {
        String v = this.getString(key);
        return v != null ? v : def;
    }

    /**
     * Gets an int value, returning the given default when missing or malformed.
     *
     * @param key config key
     * @param def default value when missing or malformed
     * @return the parsed int or the default
     */
    public int getInt(String key, int def) {
        String v = this.trimmed(key);
        if (v == null) {
            return def;
        }
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /**
     * Gets a long value, returning the given default when missing or malformed.
     *
     * @param key config key
     * @param def default value when missing or malformed
     * @return the parsed long or the default
     */
    public long getLong(String key, long def) {
        String v = this.trimmed(key);
        if (v == null) {
            return def;
        }
        try {
            return Long.parseLong(v);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /**
     * Gets a double value, returning the given default when missing or malformed.
     *
     * @param key config key
     * @param def default value when missing or malformed
     * @return the parsed double or the default
     */
    public double getDouble(String key, double def) {
        String v = this.trimmed(key);
        if (v == null) {
            return def;
        }
        try {
            return Double.parseDouble(v);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /**
     * Gets a boolean value; accepts true/false, yes/no, on/off, 1/0 (case-insensitive).
     *
     * @param key config key
     * @param def default value when missing or malformed
     * @return the parsed boolean or the default
     */
    public boolean getBoolean(String key, boolean def) {
        Boolean b = parseBoolean(this.trimmed(key));
        return b != null ? b : def;
    }

    /**
     * Gets a required string value.
     *
     * @param key config key
     * @return the config value
     * @throws NoSuchElementException if the key is absent
     */
    public @NotNull String requireString(String key) {
        String v = this.getString(key);
        if (v == null) {
            throw new NoSuchElementException("Missing config key: " + key);
        }
        return v;
    }

    /**
     * Gets a required int value.
     *
     * @param key config key
     * @return the parsed int
     * @throws NoSuchElementException if the key is absent
     * @throws IllegalStateException if the value is not a valid int
     */
    public int getInt(String key) {
        String v = this.requireString(key).trim();
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            throw new IllegalStateException("Config '" + key + "' is not an int: " + v, e);
        }
    }

    /**
     * Gets a required long value.
     *
     * @param key config key
     * @return the parsed long
     * @throws NoSuchElementException if the key is absent
     * @throws IllegalStateException if the value is not a valid long
     */
    public long getLong(String key) {
        String v = this.requireString(key).trim();
        try {
            return Long.parseLong(v);
        } catch (NumberFormatException e) {
            throw new IllegalStateException("Config '" + key + "' is not a long: " + v, e);
        }
    }

    /**
     * Gets a required double value.
     *
     * @param key config key
     * @return the parsed double
     * @throws NoSuchElementException if the key is absent
     * @throws IllegalStateException if the value is not a valid double
     */
    public double getDouble(String key) {
        String v = this.requireString(key).trim();
        try {
            return Double.parseDouble(v);
        } catch (NumberFormatException e) {
            throw new IllegalStateException("Config '" + key + "' is not a double: " + v, e);
        }
    }

    /**
     * Gets a required boolean value; accepts true/false, yes/no, on/off, 1/0 (case-insensitive).
     *
     * @throws IllegalStateException if the value is not a valid boolean
     */
    public boolean getBoolean(String key) {
        String v = this.requireString(key).trim();
        Boolean b = parseBoolean(v);
        if (b == null) {
            throw new IllegalStateException("Config '" + key + "' is not a boolean: " + v);
        }
        return b;
    }

    /** Gets an unmodifiable copy of all keys in internal storage, in insertion order. */
    public synchronized @NotNull @UnmodifiableView Set<String> keys() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(this.values.keySet()));
    }

    /** Gets an independent {@link Properties} copy of internal storage. */
    public synchronized @NotNull Properties toProperties() {
        Properties p = new Properties();
        for (Map.Entry<String, String> e : this.values.entrySet()) {
            p.setProperty(e.getKey(), e.getValue());
        }
        return p;
    }

    /** Gets the config file path; returns {@code null} for in-memory configs. */
    public Path getFile() {
        return this.file;
    }

    // ------------------------------------------------------------------ Internals

    private @Nullable String trimmed(String key) {
        String v = this.getString(key);
        return v == null ? null : v.trim();
    }

    /**
     * Parses a boolean literal; accepts true/false, yes/no, on/off, 1/0, ignoring case and surrounding whitespace.
     *
     * @return {@code null} if unrecognized
     */
    public static @Nullable Boolean parseBoolean(@Nullable String v) {
        if (v == null) {
            return null;
        }
        String s = v.trim().toLowerCase(java.util.Locale.ROOT);
        if (s.equals("true") || s.equals("yes") || s.equals("on") || s.equals("1")) {
            return Boolean.TRUE;
        }
        if (s.equals("false") || s.equals("no") || s.equals("off") || s.equals("0")) {
            return Boolean.FALSE;
        }
        return null;
    }

    private @Nullable String readSys(String key) {
        try {
            return System.getProperty(this.prefix + key);
        } catch (SecurityException e) {
            return null;
        }
    }

    private void writeSys(String key, String value) {
        try {
            System.setProperty(this.prefix + key, value);
        } catch (SecurityException ignored) {
            // Keep only internal storage if permission is denied
        }
    }

    private static void checkKey(String key) {
        if (key == null || key.isEmpty()) {
            throw new IllegalArgumentException("Config key must not be null or empty");
        }
    }

    /** Returns a diagnostic string containing the config file, prefix, and internal key set. */
    @Override
    public synchronized String toString() {
        return "Config{file=" + this.file + ", prefix='" + this.prefix + "', keys=" + this.values.keySet() + '}';
    }

    // ------------------------------------------------------------------ Builder

    /**
     * Builder for config file path, defaults, and System property synchronization options.
     *
     * <p>All setter methods return this builder to support fluent chaining.</p>
     */
    public static final class Builder {
        private Path file;
        private String prefix = "";
        private boolean syncSystem = true;
        private boolean fileOverridesSystem = false;
        private boolean autoCreate = false;
        private String header;
        private final Map<String, String> defaults = new LinkedHashMap<>();

        private Builder() {}

        /**
         * Sets the config file path; relative paths are resolved against the process working directory.
         *
         * @param path file path; {@code null} means in-memory only
         * @return this builder
         */
        public Builder file(String path) {
            this.file = path == null ? null : Paths.get(path);
            return this;
        }

        /**
         * Sets the config file path.
         *
         * @param path file path; {@code null} means in-memory only
         * @return this builder
         */
        public Builder file(Path path) {
            this.file = path;
            return this;
        }

        /**
         * Sets the System property key prefix; keys in the file do not include this prefix; defaults to empty.
         *
         * @param prefix property prefix; {@code null} uses an empty prefix
         * @return this builder
         */
        public Builder prefix(String prefix) {
            this.prefix = prefix == null ? "" : prefix;
            return this;
        }

        /**
         * Sets whether to synchronize with System properties; defaults to {@code true}.
         *
         * @param sync whether to synchronize
         * @return this builder
         */
        public Builder syncSystem(boolean sync) {
            this.syncSystem = sync;
            return this;
        }

        /**
         * Sets whether file values override existing System properties (such as -D arguments) on load; defaults to {@code false}.
         *
         * @param override whether file values override existing properties
         * @return this builder
         */
        public Builder fileOverridesSystem(boolean override) {
            this.fileOverridesSystem = override;
            return this;
        }

        /**
         * Sets whether to automatically create the file after loading when it does not exist; defaults to {@code false}.
         *
         * @param create whether to auto-create
         * @return this builder
         */
        public Builder autoCreate(boolean create) {
            this.autoCreate = create;
            return this;
        }

        /**
         * Sets the comment header written at the top of the file on save; supports multiple lines.
         *
         * @param header comment content; {@code null} means no comment
         * @return this builder
         */
        public Builder header(String header) {
            this.header = header;
            return this;
        }

        /**
         * Registers a config default value; objects are converted to strings via {@link String#valueOf(Object)}.
         *
         * @param key   config key
         * @param value default value; {@code null} does not register a default
         * @return this builder
         * @throws IllegalArgumentException if the key is {@code null} or empty
         */
        public Builder defaultValue(String key, Object value) {
            checkKey(key);
            if (value != null) {
                this.defaults.put(key, String.valueOf(value));
            }
            return this;
        }

        /**
         * Builds the config and immediately loads the file and defaults.
         *
         * @return the loaded config instance
         * @throws UncheckedIOException if loading the config file fails
         */
        public Config build() {
            return new Config(this).load();
        }
    }
}