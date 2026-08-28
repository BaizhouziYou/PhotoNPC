package com.baizhouziyou.photonpc;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;

public final class PhotoNPC implements ModInitializer {
    public static final String MOD_ID = "photonpc";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static final PhotoNpcManager NPCS = new PhotoNpcManager();
    public static final ProfileService PROFILES = new ProfileService();

    private static volatile PhotoNpcConfig config = new PhotoNpcConfig();

    @Override
    public void onInitialize() {
        try {
            reloadConfig();
        } catch (IOException e) {
            LOGGER.error("Failed to load PhotoNPC config; using Mojang by default", e);
            config = new PhotoNpcConfig();
        }

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                PhotoNpcCommands.register(dispatcher)
        );

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                NPCS.syncTo(handler.getPlayer())
        );

        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) ->
                NPCS.syncTo(player)
        );

        LOGGER.info("PhotoNPC initialized. Skin provider: {}",
                config.usesBlessingSkin() ? config.yggdrasilBaseUrl() : "Mojang");
    }

    public static PhotoNpcConfig getConfig() {
        return config;
    }

    public static void reloadConfig() throws IOException {
        config = PhotoNpcConfig.load();
    }
}
