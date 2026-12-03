package com.saib.hytalemmo.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Loads and saves one JSON file per player under {@code <data>/players/}. */
public final class SkillStorage {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path dir;
    private final Map<UUID, PlayerSkills> cache = new ConcurrentHashMap<>();
    private final Consumer<String> warn;

    public SkillStorage(Path dataDir, Consumer<String> warn) {
        this.dir = dataDir.resolve("players");
        this.warn = warn;
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            warn.accept("Could not create player data folder: " + e);
        }
    }

    public PlayerSkills get(UUID uuid) {
        return cache.computeIfAbsent(uuid, this::load);
    }

    public Collection<PlayerSkills> loaded() {
        return cache.values();
    }

    /** All players with saved data, loading files that are not cached yet (for leaderboards). */
    public List<PlayerSkills> allKnown() {
        List<PlayerSkills> out = new ArrayList<>();
        try (var stream = Files.list(dir)) {
            stream.filter(p -> p.getFileName().toString().endsWith(".json")).forEach(p -> {
                String name = p.getFileName().toString();
                try {
                    UUID id = UUID.fromString(name.substring(0, name.length() - 5));
                    out.add(get(id));
                } catch (IllegalArgumentException ignored) {
                    // not a player file
                }
            });
        } catch (IOException e) {
            warn.accept("Could not list player data: " + e);
        }
        return out;
    }

    private PlayerSkills load(UUID uuid) {
        Path file = dir.resolve(uuid + ".json");
        if (Files.exists(file)) {
            try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                PlayerSkills data = GSON.fromJson(r, PlayerSkills.class);
                if (data != null) {
                    data.uuid = uuid;
                    if (data.xp == null) {
                        data.xp = new java.util.HashMap<>();
                    }
                    data.bonusesDirty = true;
                    return data;
                }
            } catch (Exception e) {
                warn.accept("Could not read " + file + ", starting fresh: " + e);
            }
        }
        return new PlayerSkills(uuid);
    }

    public void save(PlayerSkills data) {
        if (data == null || data.uuid == null) {
            return;
        }
        Path file = dir.resolve(data.uuid + ".json");
        Path tmp = dir.resolve(data.uuid + ".json.tmp");
        try {
            String json;
            synchronized (data) {
                json = GSON.toJson(data);
                data.dirty = false;
            }
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                w.write(json);
            }
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            warn.accept("Could not save " + file + ": " + e);
        }
    }

    public void saveDirty() {
        for (PlayerSkills d : cache.values()) {
            if (d.dirty) {
                save(d);
            }
        }
    }

    public void saveAll() {
        for (PlayerSkills d : cache.values()) {
            save(d);
        }
    }

    public void unload(UUID uuid) {
        PlayerSkills d = cache.remove(uuid);
        if (d != null) {
            save(d);
        }
    }
}
