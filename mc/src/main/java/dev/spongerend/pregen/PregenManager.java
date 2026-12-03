package dev.spongerend.pregen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

import dev.spongerend.SpongeRend;

/**
 * Horizon-style world pregeneration for Fabric: generate, light and save a
 * square or circle of chunks ahead of the player, one row at a time.
 *
 * <p>The design is the same as Horizon's {@code /pregen}: a bounded band of
 * chunks is force-loaded, the band advances only when every chunk in it is
 * full, and chunks behind it are unforced so they unload and save. Unlike a
 * naive loop over {@code getChunk}, this never holds the whole radius in
 * memory and never blocks the server thread waiting for one chunk.</p>
 */
public final class PregenManager {
    /** How many chunks are force-loaded at once (one row, capped). */
    private static final int BAND_CHUNKS = 128;
    private static final long REPORT_MS = 5_000L;

    private static Task task;

    private PregenManager() {
    }

    public static boolean isRunning() {
        return task != null;
    }

    public static int start(CommandSourceStack source, int radiusBlocks, boolean circle) {
        if (task != null) {
            source.sendFailure(Component.literal("Pregen is already running: /spongerend pregen cancel"));
            return 0;
        }
        int radius = Math.max(1, radiusBlocks / 16);
        var pos = source.getPosition();
        int cx = (int) Math.floor(pos.x) >> 4;
        int cz = (int) Math.floor(pos.z) >> 4;
        ServerLevel level = source.getLevel();
        task = new Task(level, source, cx, cz, radius, circle);
        int total = task.total;
        source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
                "Pregen started: %d chunks, %s radius %d blocks around %d %d",
                total, circle ? "circle" : "square", radiusBlocks,
                (int) Math.floor(pos.x), (int) Math.floor(pos.z))), false);
        SpongeRend.LOGGER.info("pregen: {} chunks in {} around chunk {},{} (radius {} chunks)",
                total, dimName(level), cx, cz, radius);
        return total;
    }

    public static int status(CommandSourceStack source) {
        if (task == null) {
            source.sendFailure(Component.literal("No pregen is running"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(task.progress()), false);
        return task.done;
    }

    public static int pause(CommandSourceStack source, boolean paused) {
        if (task == null) {
            source.sendFailure(Component.literal("No pregen is running"));
            return 0;
        }
        task.paused = paused;
        source.sendSuccess(() -> Component.literal((paused ? "Pregen paused. " : "Pregen resumed. ") + task.progress()), false);
        return 1;
    }

    public static int cancel(CommandSourceStack source) {
        if (task == null) {
            source.sendFailure(Component.literal("No pregen is running"));
            return 0;
        }
        Task old = task;
        task = null;
        old.releaseBand();
        source.sendSuccess(() -> Component.literal("Pregen cancelled. " + old.progress()), false);
        SpongeRend.LOGGER.info("pregen: cancelled at {}/{}", old.done, old.total);
        return old.done;
    }

    /** Called from the server tick; one row is force-loaded at a time. */
    public static void tick() {
        Task current = task;
        if (current == null || current.paused) {
            return;
        }
        current.tick();
        if (current.finished()) {
            task = null;
        }
    }

    /** Unforce everything when the server stops so no tickets survive. */
    public static void stop() {
        if (task != null) {
            task.releaseBand();
            task = null;
        }
    }

    private static String dimName(ServerLevel level) {
        //? if >=1.21.11 {
        return level.dimension().identifier().toString();
        //?} else {
        //return level.dimension().location().toString();
        //?}
    }

    private static final class Task {
        private final ServerLevel level;
        private final CommandSourceStack source;
        private final int centerX;
        private final int centerZ;
        private final int radius;
        private final boolean circle;
        private final int total;
        private final long startedAt = System.currentTimeMillis();
        private final List<long[]> band = new ArrayList<>();
        private int row;
        private int nextX;
        private int rowX1;
        private int done;
        private boolean paused;
        private boolean finished;
        private long lastReport = startedAt;
        private long lastDoneAt = startedAt;

        Task(ServerLevel level, CommandSourceStack source, int centerX, int centerZ, int radius, boolean circle) {
            this.level = level;
            this.source = source;
            this.centerX = centerX;
            this.centerZ = centerZ;
            this.radius = radius;
            this.circle = circle;
            this.row = centerZ - radius;
            this.total = countTotal();
            prepareRow();
            forceSlice();
        }

        private int countTotal() {
            long n = 0;
            for (int z = centerZ - radius; z <= centerZ + radius; z++) {
                n += rowWidth(z);
            }
            return (int) Math.min(Integer.MAX_VALUE, Math.max(1, n));
        }

        private int rowWidth(int z) {
            int dz = z - centerZ;
            if (circle) {
                long r = radius;
                long rem = r * r - (long) dz * dz;
                if (rem < 0) {
                    return 0;
                }
                return (int) (2L * (long) Math.sqrt(rem) + 1L);
            }
            return 2 * radius + 1;
        }

        /** Set the x range of the current row (or move past empty rows). */
        private void prepareRow() {
            while (row <= centerZ + radius) {
                int width = rowWidth(row);
                if (width > 0) {
                    int half = (width - 1) / 2;
                    nextX = centerX - half;
                    rowX1 = centerX + half;
                    return;
                }
                row++;
            }
            nextX = 0;
            rowX1 = -1;
        }

        /** Force the next slice of the current row, capped by BAND_CHUNKS. */
        private void forceSlice() {
            band.clear();
            if (rowX1 < nextX) {
                return;
            }
            int end = Math.min(rowX1, nextX + Math.max(1, BAND_CHUNKS) - 1);
            for (int x = nextX; x <= end; x++) {
                long[] pos = {x, row};
                band.add(pos);
                try {
                    level.setChunkForced(x, row, true);
                } catch (Throwable t) {
                    SpongeRend.LOGGER.debug("pregen: force {} {} failed: {}", x, row, t.toString());
                }
            }
            nextX = end + 1;
        }

        void tick() {
            if (finished) {
                return;
            }
            if (band.isEmpty()) {
                if (nextX > rowX1) {
                    row++;
                    if (row > centerZ + radius) {
                        finish();
                        return;
                    }
                    prepareRow();
                    if (rowX1 < nextX) {
                        finish();
                        return;
                    }
                }
                forceSlice();
                return;
            }

            int before = band.size();
            for (int i = band.size() - 1; i >= 0; i--) {
                long[] pos = band.get(i);
                int x = (int) pos[0];
                int z = (int) pos[1];
                boolean loaded;
                try {
                    loaded = level.getChunkSource().getChunkNow(x, z) != null;
                } catch (Throwable t) {
                    loaded = false;
                }
                if (loaded) {
                    band.remove(i);
                    done++;
                    level.setChunkForced(x, z, false);
                }
            }
            if (band.size() != before) {
                lastDoneAt = System.currentTimeMillis();
            }

            long now = System.currentTimeMillis();
            if (now - lastReport >= REPORT_MS) {
                lastReport = now;
                report(progress());
                if (now - lastDoneAt > 60_000L) {
                    report("Pregen is waiting for the server to finish the current band ("
                            + band.size() + " chunks still loading)");
                    lastDoneAt = now;
                }
            }
        }

        private void finish() {
            if (finished) {
                return;
            }
            finished = true;
            releaseBand();
            String msg = String.format(Locale.ROOT, "Pregen done: %d chunks in %s",
                    done, duration((System.currentTimeMillis() - startedAt) / 1000.0));
            report(msg);
            SpongeRend.LOGGER.info("pregen: {}", msg);
        }

        boolean finished() {
            return finished;
        }

        String progress() {
            double seconds = Math.max(0.001, (System.currentTimeMillis() - startedAt) / 1000.0);
            double rate = done / seconds;
            int left = Math.max(0, total - done);
            String eta = rate > 0.01 ? duration(left / rate) : "unknown";
            return String.format(Locale.ROOT,
                    "Pregen: %d/%d chunks (%.1f%%), %.1f chunks/s, %s left",
                    done, total, 100.0 * done / Math.max(1, total), rate, eta);
        }

        void releaseBand() {
            for (long[] pos : band) {
                try {
                    level.setChunkForced((int) pos[0], (int) pos[1], false);
                } catch (Throwable ignored) {
                }
            }
            band.clear();
        }

        private void report(String message) {
            try {
                source.sendSuccess(() -> Component.literal(message), false);
            } catch (Throwable ignored) {
                // The player who started it may have disconnected.
            }
        }

        private static String duration(double seconds) {
            long s = Math.round(seconds);
            long h = s / 3600;
            long m = s / 60 % 60;
            s %= 60;
            if (h > 0) {
                return h + "h " + m + "m " + s + "s";
            }
            if (m > 0) {
                return m + "m " + s + "s";
            }
            return s + "s";
        }
    }
}
