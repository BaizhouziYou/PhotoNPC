package com.baizhouziyou.photonpc;

import com.mojang.authlib.GameProfile;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

/**
 * 只用来让原版 ServerPlayerEntity 初始化正确的 Player DataTracker。
 * 它不会加入世界、玩家列表，也不会创建网络连接。
 */
final class PhotoNpcPlayer extends ServerPlayerEntity {
    PhotoNpcPlayer(MinecraftServer server, ServerWorld world, GameProfile profile) {
        super(server, world, profile, SyncedClientOptions.createDefault());
        // cape / jacket / sleeves / pants / hat 全部显示。
        getDataTracker().set(PLAYER_MODEL_PARTS, (byte) 0x7F, true);
    }
}
