package com.saib.hytalemmo.systems;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Remembers which blocks players placed, so breaking them again gives no XP
 * (stops place-and-break farming). One file per world.
 */
public final class PlacedBlockTracker {

    private final Path dir;
    private final Consumer<String> warn;
    private final Map<String, LongOpenHashSet> worlds = new ConcurrentHashMap<>();
    private final Map<String, Boolean> dirty = new ConcurrentHashMap<>();

    public PlacedBlockTracker(Path dataDir, Consumer<String> warn) {
        this.dir = dataDir.resolve("placed");
        this.warn = warn;
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            warn.accept("Could not create placed-block folder: " + e);
        }
    }

    public static long pack(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    private LongOpenHashSet set(String world) {
        return worlds.computeIfAbsent(world, this::load);
    }

    public void markPlaced(String world, int x, int y, int z) {
        LongOpenHashSet s = set(world);
        synchronized (s) {
            s.add(pack(x, y, z));
        }
        dirty.put(world, true);
    }

    /** Returns true if the block was player-placed, and forgets it. */
    public boolean consumePlaced(String world, int x, int y, int z) {
        LongOpenHashSet s = set(world);
        boolean removed;
        synchronized (s) {
            removed = s.remove(pack(x, y, z));
        }
        if (removed) {
            dirty.put(world, true);
        }
        return removed;
    }

    private Path file(String world) {
        return dir.resolve(world.replaceAll("[^A-Za-z0-9_.-]", "_") + ".bin");
    }

    private LongOpenHashSet load(String world) {
        LongOpenHashSet s = new LongOpenHashSet();
        Path f = file(world);
        if (Files.exists(f)) {
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(f)))) {
                while (true) {
                    s.add(in.readLong());
                }
            } catch (EOFException done) {
                // end of file
            } catch (IOException e) {
                warn.accept("Could not read " + f + ": " + e);
            }
        }
        return s;
    }

    public void save() {
        for (var e : worlds.entrySet()) {
            if (dirty.remove(e.getKey()) == null) {
                continue;
            }
            Path f = file(e.getKey());
            Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
            LongOpenHashSet s = e.getValue();
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp)))) {
                synchronized (s) {
                    var it = s.iterator();
                    while (it.hasNext()) {
                        out.writeLong(it.nextLong());
                    }
                }
            } catch (IOException ex) {
                warn.accept("Could not save " + f + ": " + ex);
                continue;
            }
            try {
                Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException ex) {
                warn.accept("Could not save " + f + ": " + ex);
            }
        }
    }
}
