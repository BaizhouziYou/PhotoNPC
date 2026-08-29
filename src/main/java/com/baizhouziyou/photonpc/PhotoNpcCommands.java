package com.baizhouziyou.photonpc;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

public final class PhotoNpcCommands implements ModInitializer {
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
                register(dispatcher)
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

    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("photonpc")
                .requires(source -> source.hasPermissionLevel(2))
                .then(CommandManager.literal("spawn")
                        .then(CommandManager.argument("name", StringArgumentType.word())
                                .executes(context -> spawn(
                                        context.getSource(),
                                        StringArgumentType.getString(context, "name"),
                                        StringArgumentType.getString(context, "name")
                                ))
                                .then(CommandManager.argument("skin", StringArgumentType.string())
                                        .executes(context -> spawn(
                                                context.getSource(),
                                                StringArgumentType.getString(context, "name"),
                                                StringArgumentType.getString(context, "skin")
                                        )))))
                .then(CommandManager.literal("sit")
                        .then(CommandManager.argument("name", StringArgumentType.word())
                                .suggests((context, builder) -> suggestNpcNames(builder))
                                .executes(context -> setSitting(
                                        context.getSource(),
                                        StringArgumentType.getString(context, "name"),
                                        true
                                ))))
                .then(CommandManager.literal("stand")
                        .then(CommandManager.argument("name", StringArgumentType.word())
                                .suggests((context, builder) -> suggestNpcNames(builder))
                                .executes(context -> setSitting(
                                        context.getSource(),
                                        StringArgumentType.getString(context, "name"),
                                        false
                                ))))
                .then(CommandManager.literal("remove")
                        .then(CommandManager.argument("name", StringArgumentType.word())
                                .suggests((context, builder) -> suggestNpcNames(builder))
                                .executes(context -> remove(
                                        context.getSource(),
                                        StringArgumentType.getString(context, "name")
                                ))))
                .then(CommandManager.literal("removeall")
                        .executes(context -> removeAll(context.getSource())))
                .then(CommandManager.literal("reload")
                        .executes(context -> reload(context.getSource()))));
    }

    private static CompletableFuture<Suggestions> suggestNpcNames(SuggestionsBuilder builder) {
        String remaining = builder.getRemainingLowerCase();
        for (String name : NPCS.names()) {
            if (name.toLowerCase(Locale.ROOT).startsWith(remaining)) {
                builder.suggest(name);
            }
        }
        return builder.buildFuture();
    }

    private static int spawn(ServerCommandSource source, String npcName, String skinName) {
        ServerPlayerEntity player;
        try {
            player = source.getPlayerOrThrow();
        } catch (Exception e) {
            source.sendError(Text.literal("该命令只能由游戏内玩家执行。"));
            return 0;
        }

        if (npcName.isEmpty() || npcName.length() > 16) {
            source.sendError(Text.literal("NPC 名称长度必须为 1-16 个字符。"));
            return 0;
        }
        if (NPCS.contains(npcName)) {
            source.sendError(Text.literal("已经存在名为 " + npcName + " 的 PhotoNPC。"));
            return 0;
        }

        PhotoNpcConfig configSnapshot = getConfig();
        String provider = configSnapshot.usesBlessingSkin() ? "Blessing Skin" : "Mojang";
        source.sendFeedback(() -> Text.literal("正在从 " + provider + " 查询皮肤：" + skinName), false);

        PROFILES.resolve(skinName, configSnapshot).whenComplete((profile, throwable) ->
                source.getServer().execute(() -> finishSpawn(source, player, npcName, skinName, profile, throwable))
        );
        return 1;
    }

    private static void finishSpawn(
            ServerCommandSource source,
            ServerPlayerEntity player,
            String npcName,
            String skinName,
            GameProfile profile,
            Throwable throwable
    ) {
        if (throwable != null) {
            Throwable cause = throwable;
            while (cause.getCause() != null) {
                cause = cause.getCause();
            }
            source.sendError(Text.literal("皮肤查询失败：" + cause.getMessage()));
            return;
        }
        if (profile == null || profile.getId() == null) {
            source.sendError(Text.literal("皮肤查询失败：未获得有效 GameProfile。"));
            return;
        }
        if (NPCS.contains(npcName)) {
            source.sendError(Text.literal("生成期间出现同名 PhotoNPC：" + npcName));
            return;
        }

        NPCS.create(npcName, skinName, profile, player);
        source.sendFeedback(() -> Text.literal("已生成 PhotoNPC " + npcName + "，皮肤：" + skinName), true);
    }

    private static int setSitting(ServerCommandSource source, String name, boolean sitting) {
        int result = NPCS.setSitting(name, sitting, source.getServer());
        if (result < 0) {
            source.sendError(Text.literal("不存在 PhotoNPC：" + name));
            return 0;
        }
        if (result == 0) {
            source.sendFeedback(() -> Text.literal(
                    "PhotoNPC " + name + (sitting ? " 已经是坐下状态。" : " 已经是站立状态。")
            ), false);
            return 1;
        }

        source.sendFeedback(() -> Text.literal(
                "已让 PhotoNPC " + name + (sitting ? " 坐下。" : " 站起。")
        ), true);
        return 1;
    }

    private static int remove(ServerCommandSource source, String name) {
        if (!NPCS.remove(name, source.getServer())) {
            source.sendError(Text.literal("不存在 PhotoNPC：" + name));
            return 0;
        }
        source.sendFeedback(() -> Text.literal("已删除 PhotoNPC：" + name), true);
        return 1;
    }

    private static int removeAll(ServerCommandSource source) {
        int count = NPCS.removeAll(source.getServer());
        source.sendFeedback(() -> Text.literal("已删除 " + count + " 个 PhotoNPC。"), true);
        return count;
    }

    private static int reload(ServerCommandSource source) {
        try {
            reloadConfig();
            PhotoNpcConfig config = getConfig();
            NPCS.refreshSittingOffsets(source.getServer());
            String provider = config.usesBlessingSkin()
                    ? "Blessing Skin：" + config.yggdrasilBaseUrl()
                    : "Mojang";
            source.sendFeedback(() -> Text.literal(
                    "PhotoNPC 配置已重载。当前皮肤源：" + provider
                            + "；坐姿 Y 偏移：" + config.sittingYOffset
            ), true);
            return 1;
        } catch (Exception e) {
            source.sendError(Text.literal("PhotoNPC 配置重载失败：" + e.getMessage()));
            return 0;
        }
    }
}
