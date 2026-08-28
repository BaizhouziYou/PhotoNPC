package com.baizhouziyou.photonpc;

import com.mojang.authlib.GameProfile;
import net.minecraft.registry.RegistryKey;
import net.minecraft.world.World;

record PhotoNpc(
        String name,
        String skinName,
        int entityId,
        GameProfile profile,
        RegistryKey<World> worldKey,
        double x,
        double y,
        double z,
        float yaw,
        float pitch
) {
}
