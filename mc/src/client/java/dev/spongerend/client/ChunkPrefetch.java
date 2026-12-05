package dev.spongerend.client;

//? if >=26.2 {

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

import dev.spongerend.SpongeRend;

/**
 * Horizon-style streaming prefetch: while a player moves, load a small patch
 * of chunks a few chunks ahead of their velocity with a short-lived loading
 * ticket. The chunks generate and light in the background, so by the time the
 * player reaches them they come from cache instead of stalling the server.
 *
 * <p>This does not make vanilla worldgen itself faster; it hides its latency.
 * Tickets expire on their own, so no chunks stay force-loaded forever.</p>
 */
public final class ChunkPrefetch {
    private static final int INTERVAL_TICKS = 10;
    /** Ticket timeout in ticks; long enough to finish a 3x3 patch. */
    private static final long TICKET_TIMEOUT = 100L;
    private static final TicketType PREFETCH = new TicketType(TICKET_TIMEOUT, TicketType.FLAG_LOADING);
    private static final Map<UUID, Long> LAST_TARGET = new HashMap<>();

    private static int ticks;
    private static boolean logged;

    private ChunkPrefetch() {
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(ChunkPrefetch::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> LAST_TARGET.clear());
    }

    private static void tick(MinecraftServer server) {
        if (SpongeRendClient.CONFIG == null || !SpongeRendClient.CONFIG.chunkPrefetch) {
            return;
        }
        if (++ticks % INTERVAL_TICKS != 0) {
            return;
        }
        int distance = Math.max(1, Math.min(8, SpongeRendClient.CONFIG.prefetchDistance));
        for (ServerLevel level : server.getAllLevels()) {
            for (ServerPlayer player : level.players()) {
                prefetch(level, player, distance);
            }
        }
    }

    /** Test hook: add one prefetch patch at the player's chunk + distance. */
    public static void testTicket(ServerLevel level, ServerPlayer player, int distance) {
        ChunkPos current = player.chunkPosition();
        int targetX = current.x() + distance;
        int targetZ = current.z() + distance;
        level.getChunkSource().addTicketWithRadius(PREFETCH, new ChunkPos(targetX, targetZ), 1);
        SpongeRend.LOGGER.info("prefetch test: ticket at chunk {},{} (r=1)", targetX, targetZ);
    }

    private static void prefetch(ServerLevel level, ServerPlayer player, int distance) {
        Vec3 motion = player.getDeltaMovement();
        double dx = motion.x;
        double dz = motion.z;
        double length = Math.hypot(dx, dz);
        if (length < 0.08) {
            return; // standing still: vanilla already loads the view
        }
        ChunkPos current = player.chunkPosition();
        int targetX = current.x() + (int) Math.round(dx / length * distance);
        int targetZ = current.z() + (int) Math.round(dz / length * distance);
        long key = ChunkPos.pack(targetX, targetZ);
        UUID id = player.getUUID();
        Long previous = LAST_TARGET.put(id, key);
        if (previous != null && previous == key) {
            return;
        }
        level.getChunkSource().addTicketWithRadius(PREFETCH, new ChunkPos(targetX, targetZ), 1);
        if (!logged) {
            logged = true;
            SpongeRend.LOGGER.info("prefetch: streaming ahead of {} (first ticket at chunk {},{}",
                    player.getName().getString(), targetX, targetZ);
        } else {
            SpongeRend.LOGGER.debug("prefetch: {} -> chunk {},{} ({} chunks ahead)",
                    player.getName().getString(), targetX, targetZ, distance);
        }
    }
}
//?}
