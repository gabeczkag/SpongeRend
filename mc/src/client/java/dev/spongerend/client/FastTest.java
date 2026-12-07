package dev.spongerend.client;

//? if >=26.2 {

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import dev.spongerend.SpongeRend;

/** Dev/test launcher: opens or creates a flat creative FastTest world. */
public final class FastTest {
    private static boolean started;

    private FastTest() {
    }

    public static void tick(Minecraft mc) {
        if (!Boolean.getBoolean("spongerend.fasttest") || started) {
            return;
        }
        if (!(mc.gui.screen() instanceof TitleScreen)) {
            return;
        }
        started = true;
        try {
            String world = System.getProperty("spongerend.fasttest.world", "FastTest");
            var flows = mc.createWorldOpenFlows();
            if (mc.getLevelSource().levelExists(world)) {
                SpongeRend.LOGGER.info("fasttest: opening {}", world);
                flows.openWorld(world, () -> { });
            } else {
                SpongeRend.LOGGER.info("fasttest: creating flat creative {}", world);
                var settings = new LevelSettings(world, GameType.CREATIVE,
                        LevelSettings.DifficultySettings.DEFAULT, true, WorldDataConfiguration.DEFAULT);
                var options = new WorldOptions(1234L, true, false);
                boolean flat = "flat".equals(System.getProperty("spongerend.fasttest.gen", "normal"));
                flows.createFreshLevel(world, settings, options,
                        flat ? WorldPresets::createTestWorldDimensions : WorldPresets::createNormalWorldDimensions,
                        mc.gui.screen());
            }
        } catch (Throwable t) {
            SpongeRend.LOGGER.warn("fasttest: could not open FastTest: {}", t.toString());
        }
    }
}
//?}
