package com.baizhouziyou.photonpc;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

public final class PhotoNpcCommands {
    private PhotoNpcCommands() {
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
                .then(CommandManager.literal("remove")
                        .then(CommandManager.argument("name", StringArgumentType.word())
                                .executes(context -> remove(
                                        context.getSource(),
                                        StringArgumentType.getString(context, "name")
                                ))))
                .then(CommandManager.literal("removeall")
                        .executes(context -> removeAll(context.getSource())))
                .then(CommandManager.literal("reload")
                        .executes(context -> reload(context.getSource()))));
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
        if (PhotoNPC.NPCS.contains(npcName)) {
            source.sendError(Text.literal("已经存在名为 " + npcName + " 的 PhotoNPC。"));
            return 0;
        }

        PhotoNpcConfig configSnapshot = PhotoNPC.getConfig();
        String provider = configSnapshot.usesBlessingSkin() ? "Blessing Skin" : "Mojang";
        source.sendFeedback(() -> Text.literal("正在从 " + provider + " 查询皮肤：" + skinName), false);

        PhotoNPC.PROFILES.resolve(skinName, configSnapshot).whenComplete((profile, throwable) ->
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
        if (PhotoNPC.NPCS.contains(npcName)) {
            source.sendError(Text.literal("生成期间出现同名 PhotoNPC：" + npcName));
            return;
        }

        PhotoNPC.NPCS.create(npcName, skinName, profile, player);
        source.sendFeedback(() -> Text.literal("已生成 PhotoNPC " + npcName + "，皮肤：" + skinName), true);
    }

    private static int remove(ServerCommandSource source, String name) {
        if (!PhotoNPC.NPCS.remove(name, source.getServer())) {
            source.sendError(Text.literal("不存在 PhotoNPC：" + name));
            return 0;
        }
        source.sendFeedback(() -> Text.literal("已删除 PhotoNPC：" + name), true);
        return 1;
    }

    private static int removeAll(ServerCommandSource source) {
        int count = PhotoNPC.NPCS.removeAll(source.getServer());
        source.sendFeedback(() -> Text.literal("已删除 " + count + " 个 PhotoNPC。"), true);
        return count;
    }

    private static int reload(ServerCommandSource source) {
        try {
            PhotoNPC.reloadConfig();
            PhotoNpcConfig config = PhotoNPC.getConfig();
            String provider = config.usesBlessingSkin()
                    ? "Blessing Skin：" + config.yggdrasilBaseUrl()
                    : "Mojang";
            source.sendFeedback(() -> Text.literal("PhotoNPC 配置已重载。当前皮肤源：" + provider), true);
            return 1;
        } catch (Exception e) {
            source.sendError(Text.literal("PhotoNPC 配置重载失败：" + e.getMessage()));
            return 0;
        }
    }
}
