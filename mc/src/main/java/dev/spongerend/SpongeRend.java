package dev.spongerend;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.fabricmc.api.ModInitializer;

import dev.spongerend.pregen.PregenCommands;

/**
 * SpongeRend entrypoint. Heavy lifting lives on the client side
 * ({@code dev.spongerend.client}); this class only carries the mod identity
 * and shared logging.
 */
public class SpongeRend implements ModInitializer {
    public static final String MOD_ID = "spongerend";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        PregenCommands.register();
        LOGGER.info("SpongeRend initialized");
    }
}
