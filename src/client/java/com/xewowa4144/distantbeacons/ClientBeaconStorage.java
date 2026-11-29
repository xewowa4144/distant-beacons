package com.xewowa4144.distantbeacons;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.block.entity.BeaconBeamOwner;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;

/** Client-side per-server cache for beacons discovered in chunks sent to the player. */
public final class ClientBeaconStorage {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Map<BeaconKey, BeaconBeamPayload> BEACONS = new LinkedHashMap<>();
    // Cached beacons grouped by the chunk they sit in, so a loading chunk is one lookup,
    // not a scan of the whole list. Only ever changed through putEntry/dropEntry/clearEntries.
    private static final Map<ChunkKey, Set<BeaconKey>> CHUNK_INDEX = new HashMap<>();
    private static final Set<BeaconKey> SERVER_AUTHORITATIVE = new HashSet<>();
    // Whether stained glass sits directly on top of each real beacon (last observed in the world).
    private static final Map<BeaconKey, Boolean> GLASS_DIRECT = new java.util.HashMap<>();
    // Beacons the player turned off in the manager. Kept separate from the server's
    // "beam is active" state so a transient server update cannot overwrite the choice.
    private static final Set<BeaconKey> USER_DISABLED = new HashSet<>();
    // Names the player gave to beacons. Kept apart from the beacon data so server updates
    // never touch them, and so a name survives a beacon being briefly dropped from the list.
    private static final Map<BeaconKey, String> NAMES = new HashMap<>();
    public static final int MAX_NAME_LENGTH = 32;
    private static String serverIdentity;
    private static Path storageFile;
    private static boolean connectionInitialized;
    private static boolean localDiscoveryEnabled;

    private ClientBeaconStorage() {}

    /** Snapshot for the beacon-management UI. */
    public static List<BeaconBeamPayload> getBeacons() {
        return List.copyOf(BEACONS.values());
    }

    /**
     * True if a stained glass block sits directly on top of the beacon, false if not,
     * null if never observed. Reads the live world when the chunk is loaded and
     * remembers the answer for when it is not.
     */
    public static Boolean glassDirectlyAbove(BeaconBeamPayload entry) {
        BeaconKey key = BeaconKey.of(entry);
        Minecraft mc = Minecraft.getInstance();
        var level = mc.level;
        if (level != null
            && level.dimension().identifier().toString().equals(entry.dimension())
            && level.getChunkSource().hasChunk(entry.x() >> 4, entry.z() >> 4)) {
            BlockPos above = new BlockPos(entry.x(), entry.y() + 1, entry.z());
            boolean glass = isBeamTintBlock(level.getBlockState(above).getBlock());
            Boolean previous = GLASS_DIRECT.put(key, glass);
            if (previous == null || previous != glass) {
                save();
            }
            return glass;
        }
        return GLASS_DIRECT.get(key);
    }

    private static boolean isBeamTintBlock(net.minecraft.world.level.block.Block block) {
        String path = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).getPath();
        return path.endsWith("stained_glass") || path.endsWith("stained_glass_pane");
    }

    /**
     * The latest stored entry for the same beacon. The manager's buttons capture the
     * entry they were built with, which goes stale when the server sends new beam data
     * while the screen is open, so actions must always start from this.
     */
    public static BeaconBeamPayload current(BeaconBeamPayload entry) {
        return BEACONS.getOrDefault(BeaconKey.of(entry), entry);
    }

    /** Enable or disable a cached entry without deleting its data. */
    public static void setEnabled(BeaconBeamPayload stale, boolean enabled) {
        BeaconKey key = BeaconKey.of(stale);
        BeaconBeamPayload old = current(stale);
        if (enabled) USER_DISABLED.remove(key); else USER_DISABLED.add(key);
        BeaconBeamPayload updated = new BeaconBeamPayload(old.dimension(), old.x(), old.y(), old.z(), enabled, old.realBeam(), old.sections());
        putEntry(key, updated);
        if (enabled && !updated.sections().isEmpty()) BeaconBeamRenderer.accept(updated);
        else BeaconBeamRenderer.remove(old);
        save();
    }

    /** Delete an entry from the local manager and render cache. */
    /** The name given to this beacon, or an empty string. */
    public static String nameOf(BeaconBeamPayload entry) {
        return NAMES.getOrDefault(BeaconKey.of(entry), "");
    }

    /** Sets or, when blank, clears a beacon's name. */
    public static void setName(BeaconBeamPayload entry, String name) {
        BeaconKey key = BeaconKey.of(entry);
        String cleaned = name == null ? "" : name.trim();
        if (cleaned.length() > MAX_NAME_LENGTH) {
            cleaned = cleaned.substring(0, MAX_NAME_LENGTH);
        }
        if (cleaned.isEmpty()) {
            NAMES.remove(key);
        } else {
            NAMES.put(key, cleaned);
        }
        save();
    }

    public static void delete(BeaconBeamPayload stale) {
        BeaconBeamPayload payload = current(stale);

        dropEntry(BeaconKey.of(payload));
        GLASS_DIRECT.remove(BeaconKey.of(payload));
        USER_DISABLED.remove(BeaconKey.of(payload));
        NAMES.remove(BeaconKey.of(payload));
        SERVER_AUTHORITATIVE.remove(BeaconKey.of(payload));
        BeaconBeamRenderer.remove(payload);
        save();
    }

    /** Adds or replaces a manually configured beam. */
    public static void addManual(String dimension, int x, int y, int z, int color) {
        addManual(dimension, x, y, z, color, "");
    }

    /** Adds a manual beam. A blank name leaves any existing name at those coordinates alone. */
    public static void addManual(String dimension, int x, int y, int z, int color, String name) {
        BeaconBeamPayload payload = new BeaconBeamPayload(dimension, x, y, z, true, false,
            List.of(new BeaconBeamPayload.Section(color & 0xFFFFFF, 1)));
        BeaconKey key = BeaconKey.of(payload);
        putEntry(key, payload);

        String cleaned = name == null ? "" : name.trim();
        if (cleaned.length() > MAX_NAME_LENGTH) {
            cleaned = cleaned.substring(0, MAX_NAME_LENGTH);
        }
        if (!cleaned.isEmpty()) {
            NAMES.put(key, cleaned);
        }

        BeaconBeamRenderer.accept(payload);
        save();
    }

    /** Updates the color of a manually configured fake beam. */
    /** Moves a manual beam to new coordinates. Returns an error message, or null on success. */
    public static String moveManual(BeaconBeamPayload stale, int x, int y, int z) {
        BeaconBeamPayload old = current(stale);
        if (old.realBeam()) {
            return "Only manual beams can be moved.";
        }

        BeaconKey oldKey = BeaconKey.of(old);
        BeaconKey newKey = new BeaconKey(old.dimension(), x, y, z);
        if (newKey.equals(oldKey)) {
            return null;
        }
        if (BEACONS.containsKey(newKey)) {
            return "A beacon already exists at those coordinates.";
        }

        boolean userDisabled = USER_DISABLED.contains(oldKey);
        String name = NAMES.remove(oldKey);
        dropEntry(oldKey);
        GLASS_DIRECT.remove(oldKey);
        USER_DISABLED.remove(oldKey);
        BeaconBeamRenderer.remove(old);

        BeaconBeamPayload moved = new BeaconBeamPayload(
            old.dimension(), x, y, z, old.active(), false, old.sections()
        );
        putEntry(newKey, moved);
        if (userDisabled) {
            USER_DISABLED.add(newKey);
        }
        if (name != null) {
            NAMES.put(newKey, name);
        }
        if (moved.active() && !moved.sections().isEmpty()) {
            BeaconBeamRenderer.accept(moved);
        }
        save();
        return null;
    }

    public static void setManualColor(BeaconBeamPayload stale, int color) {
        BeaconBeamPayload old = current(stale);
        if (old.realBeam() || old.sections().isEmpty()) return;
        BeaconBeamPayload updated = new BeaconBeamPayload(old.dimension(), old.x(), old.y(), old.z(),
            old.active(), false, List.of(new BeaconBeamPayload.Section(color & 0xFFFFFF, old.sections().get(0).height())));
        putEntry(BeaconKey.of(old), updated);
        BeaconBeamRenderer.remove(old);
        if (updated.active()) BeaconBeamRenderer.accept(updated);
        save();
    }

    /** Selects the current server database and restores its previously discovered beacons. */
    public static void connect(Minecraft client) {
        save();
        clearEntries();
        SERVER_AUTHORITATIVE.clear();
        GLASS_DIRECT.clear();
        USER_DISABLED.clear();
        NAMES.clear();
        BeaconBeamRenderer.clear();
        connectionInitialized = true;
        serverIdentity = null;
        storageFile = null;
        localDiscoveryEnabled = false;

        // Always initialize the client-side database. Fake/manual beacons are local
        // client data even when real beacons are synchronized by an integrated or
        // Distant Beacons multiplayer server. Previously those two paths returned
        // before storageFile was assigned, making save() silently do nothing.
        boolean integratedServer = client.getSingleplayerServer() != null;
        ServerData serverData = client.getCurrentServer();
        if (integratedServer) {
            String worldName = client.getSingleplayerServer().getWorldData().getLevelName();
            serverIdentity = "singleplayer:" + worldName;
        } else {
            serverIdentity = serverData == null
                ? "server:unknown"
                : "server:" + serverData.ip.trim().toLowerCase(java.util.Locale.ROOT);
        }
        storageFile = FabricLoader.getInstance().getConfigDir()
            .resolve("distantbeacons")
            .resolve(sha256(serverIdentity) + ".json");
        load();

        // Integrated singleplayer already uses the original server-side tracker for
        // real beacons, but keeps its own client file for manually added fake beams.
        if (integratedServer) {
            DistantBeaconsMod.LOGGER.info("Distant Beacons: using integrated server synchronization; local fake-beacon storage is {}", storageFile);
            return;
        }

        // Fabric synchronizes registered payload types during connection. This marker
        // exists only on servers running Distant Beacons. Keep local fake-beacon storage
        // active in this mode too; only local real-beacon discovery stays disabled.
        boolean serverHasDistantBeacons = ClientPlayNetworking.canSend(BeaconCapabilityPayload.TYPE);
        if (serverHasDistantBeacons) {
            DistantBeaconsMod.LOGGER.info("Distant Beacons server detected; using server synchronization and local fake-beacon storage at {}", storageFile);
            return;
        }

        localDiscoveryEnabled = true;
        DistantBeaconsMod.LOGGER.info("Distant Beacons server not detected; enabling local beacon cache for {}", serverIdentity);
    }

    /** Saves the current database and releases the active server identity on disconnect. */
    public static void disconnect() {
        save();
        clearEntries();
        SERVER_AUTHORITATIVE.clear();
        GLASS_DIRECT.clear();
        USER_DISABLED.clear();
        NAMES.clear();
        serverIdentity = null;
        storageFile = null;
        connectionInitialized = false;
        localDiscoveryEnabled = false;
        BeaconBeamRenderer.clear();
    }

    /** Removes a locally cached beacon when its block entity is actually destroyed. */
    public static void removeBeacon(net.minecraft.world.level.Level level, BlockPos pos) {
        if (!localDiscoveryEnabled || level == null || pos == null) {
            return;
        }

        BeaconKey key = new BeaconKey(
            level.dimension().identifier().toString(), pos.getX(), pos.getY(), pos.getZ()
        );
        BeaconBeamPayload removed = dropEntry(key);
        if (removed != null) {
            NAMES.remove(key);
            BeaconBeamRenderer.remove(removed);
            save();
            DistantBeaconsMod.LOGGER.debug("Removed destroyed beacon from local cache at {}", pos);
        }
    }

    /** The server reported a destroyed real beacon: forget it completely. Manual beams are never touched. */
    public static void removeServerBeacon(BeaconRemovedPayload payload) {
        ensureConnected();
        BeaconKey key = new BeaconKey(payload.dimension(), payload.x(), payload.y(), payload.z());
        BeaconBeamPayload removed = BEACONS.get(key);
        if (removed == null || !removed.realBeam()) {
            return;
        }
        forget(key, removed);
        save();
    }

    /**
     * Sent on join with every beacon the server knows. Any cached REAL beacon that is not in
     * the list no longer exists (destroyed while offline, in another dimension, etc.), so it
     * is dropped. Manual beams are never touched.
     */
    public static void syncRegistry(BeaconRegistryPayload payload) {
        ensureConnected();
        Set<BeaconKey> known = new HashSet<>();
        for (BeaconRegistryPayload.Key k : payload.beacons()) {
            known.add(new BeaconKey(k.dimension(), k.x(), k.y(), k.z()));
        }

        List<Map.Entry<BeaconKey, BeaconBeamPayload>> stale = new ArrayList<>();
        for (Map.Entry<BeaconKey, BeaconBeamPayload> entry : BEACONS.entrySet()) {
            if (entry.getValue().realBeam() && !known.contains(entry.getKey())) {
                stale.add(entry);
            }
        }
        for (Map.Entry<BeaconKey, BeaconBeamPayload> entry : stale) {
            forget(entry.getKey(), entry.getValue());
        }
        if (!stale.isEmpty()) {
            DistantBeaconsMod.LOGGER.info("Distant Beacons: dropped {} cached beacons missing from the server registry", stale.size());
            save();
        }
    }

    private static void forget(BeaconKey key, BeaconBeamPayload removed) {
        dropEntry(key);
        GLASS_DIRECT.remove(key);
        USER_DISABLED.remove(key);
        NAMES.remove(key);
        SERVER_AUTHORITATIVE.remove(key);
        BeaconBeamRenderer.remove(removed);
    }

    /** Receives a server-synchronized update, which takes priority over local chunk snapshots. */
    public static void acceptServerPayload(BeaconBeamPayload payload) {
        ensureConnected();
        // A real beacon without a working beam is not listed: forget it until it works again.
        if (payload.realBeam() && !payload.active()) {
            BeaconBeamPayload existing = BEACONS.get(BeaconKey.of(payload));
            if (existing != null) {
                dropWithoutBeam(existing);
                save();
            }
            return;
        }
        SERVER_AUTHORITATIVE.add(BeaconKey.of(payload));
        // The server read the real block above the beacon, so trust it over any cached guess.
        if (payload.glassState() != 0) {
            GLASS_DIRECT.put(BeaconKey.of(payload), payload.glassState() == 2);
        }
        store(payload);
    }

    private static void acceptLocal(BeaconBeamPayload payload) {
        ensureConnected();
        BeaconKey key = BeaconKey.of(payload);
        // On a server with the mod, its data wins: local discovery only fills in beacons that
        // have no entry at all (for example right after you press Delete in the manager).
        if (!localDiscoveryEnabled && BEACONS.containsKey(key)) {
            return;
        }
        if (SERVER_AUTHORITATIVE.contains(key)) {
            return;
        }
        store(payload);
    }

    private static void store(BeaconBeamPayload payload) {
        BeaconKey key = BeaconKey.of(payload);
        BeaconBeamPayload previous = BEACONS.get(key);

        // Server/chunk updates report whether the beam exists; they must never undo the
        // player's manager choice. A chunk reload briefly reports "no beam" until vanilla
        // recomputes it, so the manager's enabled state is tracked separately.
        if (payload.active() && USER_DISABLED.contains(key)) {
            payload = new BeaconBeamPayload(payload.dimension(), payload.x(), payload.y(), payload.z(),
                false, payload.realBeam(), payload.sections());
        }

        putEntry(key, payload);
        if (payload.active()) BeaconBeamRenderer.accept(payload);
        else BeaconBeamRenderer.remove(payload);
        if (!payload.equals(previous)) {
            save();
        }
    }

    private static void ensureConnected() {
        if (!connectionInitialized) {
            connect(Minecraft.getInstance());
        }
    }

    /** Inspects block entities in a chunk already delivered to the client. Never requests chunks. */
    public static void discoverChunk(LevelChunk chunk) {
        ensureConnected();

        for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
            if (blockEntity instanceof BeaconBlockEntity beacon && needsLocalDiscovery(beacon)) {
                rememberBeacon(beacon);
            }
        }

        // Absence from the block-entity snapshot proves nothing (block entities can arrive
        // later than the chunk), which is why destruction is judged from block states above
        // and deactivation only after the beam stays empty for a long time (see rememberBeacon).
    }

    /**
     * Checks every cached REAL beacon whose coordinates are inside the area the client has
     * loaded (its render distance) against the actual world, and updates the entries:
     *  - the block there is no longer a beacon: the entry is deleted;
     *  - it is still a beacon (vanilla servers only): the entry follows the live beam, active
     *    with the current colors, or inactive if the beam is gone.
     * Beacons outside the loaded area are left exactly as cached, since nothing can be known.
     */
    public static void verifyLoadedBeacons() {
        ensureConnected();
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        String dimension = level.dimension().identifier().toString();

        boolean changed = false;
        List<BeaconBeamPayload> destroyed = new ArrayList<>();
        for (BeaconBeamPayload cached : new ArrayList<>(BEACONS.values())) {
            if (!cached.realBeam() || !cached.dimension().equals(dimension)
                || !level.getChunkSource().hasChunk(cached.x() >> 4, cached.z() >> 4)) {
                continue;
            }

            BlockPos pos = new BlockPos(cached.x(), cached.y(), cached.z());
            if (!level.getBlockState(pos).is(Blocks.BEACON)) {
                destroyed.add(cached);
                continue;
            }

            if (isUnpowered(level, BeaconKey.of(cached))) {
                dropWithoutBeam(cached);
                changed = true;
                continue;
            }

            // Servers with the mod report beam state themselves; only vanilla servers need this.
            if (localDiscoveryEnabled
                && !SERVER_AUTHORITATIVE.contains(BeaconKey.of(cached))
                && level.getBlockEntity(pos) instanceof BeaconBlockEntity beacon) {
                if (beacon.getBeamSections().isEmpty()) {
                    dropWithoutBeam(cached);
                    changed = true;
                } else {
                    rememberBeacon(beacon);
                }
            }
        }

        for (BeaconBeamPayload entry : destroyed) {
            forget(BeaconKey.of(entry), entry);
        }
        if (!destroyed.isEmpty()) {
            DistantBeaconsMod.LOGGER.info("Distant Beacons: dropped {} cached beacons that no longer exist", destroyed.size());
        }
        if (changed || !destroyed.isEmpty()) {
            save();
        }
    }

    /**
     * Removes a REAL beacon that exists but has no working beam (e.g. its pyramid was broken).
     * The player's own enabled/disabled choice is kept, so it is restored if the beacon works again.
     */
    private static void dropWithoutBeam(BeaconBeamPayload entry) {
        BeaconKey key = BeaconKey.of(entry);
        dropEntry(key);
        SERVER_AUTHORITATIVE.remove(key);
        BeaconBeamRenderer.remove(entry);
    }

    /**
     * A beacon only works with a complete first pyramid layer (3x3 of base blocks right below
     * it). Returns false only when that is certain; if any chunk the layer touches is not
     * loaded yet, nothing can be known and this returns true.
     */
    private static boolean hasBasePyramid(Level level, BeaconKey key) {
        for (int cx = (key.x() - 1) >> 4; cx <= (key.x() + 1) >> 4; cx++) {
            for (int cz = (key.z() - 1) >> 4; cz <= (key.z() + 1) >> 4; cz++) {
                if (!level.getChunkSource().hasChunk(cx, cz)) {
                    return true;
                }
            }
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockPos below = new BlockPos(key.x() + dx, key.y() - 1, key.z() + dz);
                if (!level.getBlockState(below).is(BlockTags.BEACON_BASE_BLOCKS)) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Walking up from the beacon to the surface, the first block that stops light completely
     * (bedrock excepted) blocks the beam; stained glass lets it through. Reads only the
     * beacon's own column, which must be loaded.
     */
    private static boolean isBeamBlocked(Level level, BeaconKey key) {
        int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, key.x(), key.z());
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(key.x(), 0, key.z());
        for (int y = key.y() + 1; y <= top; y++) {
            pos.setY(y);
            if (blocksBeam(level, pos, level.getBlockState(pos))) {
                return true;
            }
        }
        return false;
    }

    // A full, opaque cube stops the beam. Glass, leaves, ice and partial blocks like slabs and
    // stairs let it through. Tinted glass is the one see-through block that still stops it.
    private static boolean blocksBeam(Level level, BlockPos pos, BlockState state) {
        if (state.is(Blocks.BEDROCK)) {
            return false;
        }
        if (state.is(Blocks.TINTED_GLASS)) {
            return true;
        }
        return state.canOcclude() && Block.isShapeFullBlock(state.getCollisionShape(level, pos));
    }

    /** True when the beacon cannot be producing a beam: no pyramid, or something blocks the beam. */
    private static boolean isUnpowered(Level level, BeaconKey key) {
        return !hasBasePyramid(level, key) || isBeamBlocked(level, key);
    }

    /**
     * Goes through only the chunks that hold a cached beacon (never the chunks the player
     * merely renders). For each one that is loaded on the client, every cached REAL beacon in
     * it is checked against the real blocks: a beacon whose block is gone is forgotten, and one
     * that still stands but lost its pyramid is dropped from the list until it works again.
     * Chunks that are not loaded are skipped: nothing can be known about them.
     */
    public static void verifyStoredChunks() {
        if (CHUNK_INDEX.isEmpty()) {
            return;
        }
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        ensureConnected();
        String dimension = level.dimension().identifier().toString();

        List<BeaconBeamPayload> destroyed = new ArrayList<>();
        List<BeaconBeamPayload> unpowered = new ArrayList<>();
        for (Map.Entry<ChunkKey, Set<BeaconKey>> stored : CHUNK_INDEX.entrySet()) {
            ChunkKey chunk = stored.getKey();
            if (!chunk.dimension().equals(dimension)
                || !level.getChunkSource().hasChunk(chunk.x(), chunk.z())) {
                continue;
            }
            for (BeaconKey key : stored.getValue()) {
                BeaconBeamPayload cached = BEACONS.get(key);
                if (cached == null || !cached.realBeam()) {
                    continue;
                }
                if (!level.getBlockState(new BlockPos(key.x(), key.y(), key.z())).is(Blocks.BEACON)) {
                    destroyed.add(cached);
                } else if (isUnpowered(level, key)) {
                    unpowered.add(cached);
                }
            }
        }

        for (BeaconBeamPayload entry : destroyed) {
            forget(BeaconKey.of(entry), entry);
        }
        for (BeaconBeamPayload entry : unpowered) {
            dropWithoutBeam(entry);
        }
        if (!destroyed.isEmpty() || !unpowered.isEmpty()) {
            DistantBeaconsMod.LOGGER.info("Distant Beacons: dropped {} destroyed and {} unpowered cached beacons",
                destroyed.size(), unpowered.size());
            save();
        }
    }

    /** Called after vanilla applies beacon block-entity NBT, including multiplayer update packets. */
    public static void discoverBeaconData(BeaconBlockEntity beacon) {
        ensureConnected();
        if (beacon == null || beacon.getLevel() != Minecraft.getInstance().level || !needsLocalDiscovery(beacon)) {
            return;
        }
        rememberBeacon(beacon);
    }

    /**
     * On a vanilla server every nearby beacon is discovered locally. On a server with the mod
     * only beacons with no entry are, so the cheap check here keeps the per-tick cost to a lookup.
     */
    private static boolean needsLocalDiscovery(BeaconBlockEntity beacon) {
        if (localDiscoveryEnabled) {
            return true;
        }
        if (beacon.getLevel() == null) {
            return false;
        }
        BlockPos pos = beacon.getBlockPos();
        return !BEACONS.containsKey(new BeaconKey(
            beacon.getLevel().dimension().identifier().toString(), pos.getX(), pos.getY(), pos.getZ()
        ));
    }

    private static void rememberBeacon(BeaconBlockEntity beacon) {
        BlockPos pos = beacon.getBlockPos();
        List<BeaconBeamPayload.Section> sections = new ArrayList<>();
        for (BeaconBeamOwner.Section section : beacon.getBeamSections()) {
            sections.add(new BeaconBeamPayload.Section(section.getColor(), section.getHeight()));
        }

        if (beacon.getLevel() == null) {
            return;
        }

        BeaconKey key = new BeaconKey(
            beacon.getLevel().dimension().identifier().toString(), pos.getX(), pos.getY(), pos.getZ()
        );

        // Stale beam data can linger after the pyramid breaks or the beam gets blocked;
        // judge from the real blocks, never from the beacon's own beam data.
        if (isUnpowered(beacon.getLevel(), key)) {
            return;
        }

        // An empty snapshot proves nothing here (a freshly loaded beacon has no beam yet while
        // vanilla computes it). Deactivation is decided by verifyLoadedBeacons() from the menu.
        if (sections.isEmpty()) {
            return;
        }

        BeaconBeamPayload payload = new BeaconBeamPayload(
            beacon.getLevel().dimension().identifier().toString(),
            pos.getX(), pos.getY(), pos.getZ(),
            true, true, List.copyOf(sections)
        );
        acceptLocal(payload);
    }

    private static void load() {
        if (storageFile == null || !Files.isRegularFile(storageFile)) {
            return;
        }

        try {
            JsonObject root = GSON.fromJson(Files.readString(storageFile), JsonObject.class);
            if (root == null || !root.has("server") || !serverIdentity.equals(root.get("server").getAsString())) {
                return;
            }

            JsonArray namedBeacons = root.getAsJsonArray("names");
            if (namedBeacons != null) {
                for (JsonElement element : namedBeacons) {
                    JsonObject item = element.getAsJsonObject();
                    NAMES.put(
                        new BeaconKey(item.get("dimension").getAsString(), item.get("x").getAsInt(),
                            item.get("y").getAsInt(), item.get("z").getAsInt()),
                        item.get("name").getAsString()
                    );
                }
            }

            JsonArray entries = root.getAsJsonArray("beacons");
            if (entries == null) {
                return;
            }

            for (JsonElement element : entries) {
                JsonObject item = element.getAsJsonObject();
                String dimension = item.get("dimension").getAsString();
                int x = item.get("x").getAsInt();
                int y = item.get("y").getAsInt();
                int z = item.get("z").getAsInt();
                boolean active = item.get("active").getAsBoolean();
                boolean realBeam = !item.has("realBeam") || item.get("realBeam").getAsBoolean();
                JsonArray sectionArray = item.getAsJsonArray("sections");
                List<BeaconBeamPayload.Section> sections = new ArrayList<>();
                if (sectionArray != null) {
                    for (JsonElement sectionElement : sectionArray) {
                        JsonObject section = sectionElement.getAsJsonObject();
                        sections.add(new BeaconBeamPayload.Section(
                            section.get("color").getAsInt(), section.get("height").getAsInt()
                        ));
                    }
                }

                // Real beacons without a working beam are not listed (older cache files kept them).
                boolean userOff = item.has("userDisabled") && item.get("userDisabled").getAsBoolean();
                if (realBeam && !active && !userOff) {
                    continue;
                }

                BeaconBeamPayload payload = new BeaconBeamPayload(
                    dimension, x, y, z, active, realBeam, List.copyOf(sections)
                );
                putEntry(BeaconKey.of(payload), payload);
                if (item.has("userDisabled")) {
                    if (item.get("userDisabled").getAsBoolean()) USER_DISABLED.add(BeaconKey.of(payload));
                } else if (!realBeam && !active) {
                    // Older cache files: only the player can turn a manual beam off.
                    USER_DISABLED.add(BeaconKey.of(payload));
                }
                if (item.has("glassDirect")) {
                    GLASS_DIRECT.put(BeaconKey.of(payload), item.get("glassDirect").getAsBoolean());
                }
                if (active && !sections.isEmpty()) {
                    BeaconBeamRenderer.accept(payload);
                }
            }
            DistantBeaconsMod.LOGGER.info("Loaded {} cached beacons for {}", BEACONS.size(), serverIdentity);
        } catch (Exception exception) {
            DistantBeaconsMod.LOGGER.error("Could not load the local Distant Beacons cache", exception);
        }
    }

    // Bumped on every change to the stored beacons so open screens know to refresh.
    private static int version;

    public static int version() {
        return version;
    }

    private static void putEntry(BeaconKey key, BeaconBeamPayload payload) {
        BEACONS.put(key, payload);
        CHUNK_INDEX.computeIfAbsent(ChunkKey.of(key), c -> new HashSet<>()).add(key);
    }

    private static BeaconBeamPayload dropEntry(BeaconKey key) {
        BeaconBeamPayload removed = BEACONS.remove(key);
        ChunkKey chunk = ChunkKey.of(key);
        Set<BeaconKey> inChunk = CHUNK_INDEX.get(chunk);
        if (inChunk != null) {
            inChunk.remove(key);
            if (inChunk.isEmpty()) {
                CHUNK_INDEX.remove(chunk);
            }
        }
        return removed;
    }

    private static void clearEntries() {
        BEACONS.clear();
        CHUNK_INDEX.clear();
    }

    private static void save() {
        version++;
        if (storageFile == null || serverIdentity == null) {
            return;
        }

        JsonObject root = new JsonObject();
        root.addProperty("format", 1);
        root.addProperty("server", serverIdentity);
        JsonArray entries = new JsonArray();
        for (BeaconBeamPayload payload : BEACONS.values()) {
            JsonObject item = new JsonObject();
            item.addProperty("dimension", payload.dimension());
            item.addProperty("x", payload.x());
            item.addProperty("y", payload.y());
            item.addProperty("z", payload.z());
            item.addProperty("active", payload.active());
            item.addProperty("realBeam", payload.realBeam());
            if (USER_DISABLED.contains(BeaconKey.of(payload))) {
                item.addProperty("userDisabled", true);
            }
            Boolean glassDirect = GLASS_DIRECT.get(BeaconKey.of(payload));
            if (glassDirect != null) {
                item.addProperty("glassDirect", glassDirect);
            }
            JsonArray sections = new JsonArray();
            for (BeaconBeamPayload.Section section : payload.sections()) {
                JsonObject sectionJson = new JsonObject();
                sectionJson.addProperty("color", section.color());
                sectionJson.addProperty("height", section.height());
                sections.add(sectionJson);
            }
            item.add("sections", sections);
            entries.add(item);
        }
        root.add("beacons", entries);

        JsonArray names = new JsonArray();
        for (Map.Entry<BeaconKey, String> named : NAMES.entrySet()) {
            JsonObject item = new JsonObject();
            item.addProperty("dimension", named.getKey().dimension());
            item.addProperty("x", named.getKey().x());
            item.addProperty("y", named.getKey().y());
            item.addProperty("z", named.getKey().z());
            item.addProperty("name", named.getValue());
            names.add(item);
        }
        root.add("names", names);

        try {
            Files.createDirectories(storageFile.getParent());
            Path temporaryFile = storageFile.resolveSibling(storageFile.getFileName() + ".tmp");
            Files.writeString(temporaryFile, GSON.toJson(root), StandardCharsets.UTF_8);
            try {
                Files.move(temporaryFile, storageFile,
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicMoveUnsupported) {
                Files.move(temporaryFile, storageFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            DistantBeaconsMod.LOGGER.error("Could not save the local Distant Beacons cache", exception);
        }
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                result.append(String.format(java.util.Locale.ROOT, "%02x", b));
            }
            return result.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    private record ChunkKey(String dimension, int x, int z) {
        private static ChunkKey of(BeaconKey key) {
            return new ChunkKey(key.dimension(), key.x() >> 4, key.z() >> 4);
        }
    }

    private record BeaconKey(String dimension, int x, int y, int z) {
        private static BeaconKey of(BeaconBeamPayload payload) {
            return new BeaconKey(payload.dimension(), payload.x(), payload.y(), payload.z());
        }
    }
}