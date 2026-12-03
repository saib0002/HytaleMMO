package com.saib.hytalemmo.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

/** Reads config.json, writing the defaults first if it does not exist. */
public final class ConfigLoader {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private ConfigLoader() {}

    public static MMOConfig load(Path dataDir, Consumer<String> warn) {
        Path file = dataDir.resolve("config.json");
        try {
            Files.createDirectories(dataDir);
            if (!Files.exists(file)) {
                MMOConfig defaults = new MMOConfig();
                write(file, defaults);
                return defaults;
            }
            try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                MMOConfig cfg = GSON.fromJson(r, MMOConfig.class);
                if (cfg == null) {
                    cfg = new MMOConfig();
                }
                // Write back so new options added in updates show up in the file.
                write(file, cfg);
                return cfg;
            }
        } catch (Exception e) {
            warn.accept("Could not read " + file + ", using defaults: " + e);
            return new MMOConfig();
        }
    }

    private static void write(Path file, MMOConfig cfg) throws IOException {
        try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            GSON.toJson(cfg, w);
        }
    }
}
