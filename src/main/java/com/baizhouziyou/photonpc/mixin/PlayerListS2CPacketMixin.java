package com.baizhouziyou.photonpc.mixin;
import com.baizhouziyou.photonpc.PhotoNpcManager.PlayerListPacketAccess;

import net.minecraft.network.packet.s2c.play.PlayerListS2CPacket;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;

import java.util.List;

@Mixin(PlayerListS2CPacket.class)
public abstract class PlayerListS2CPacketMixin implements PlayerListPacketAccess {
    @Shadow
    @Final
    @Mutable
    private List<PlayerListS2CPacket.Entry> entries;

    @Override
    public void photonpc$setEntries(List<PlayerListS2CPacket.Entry> entries) {
        this.entries = entries;
    }
}
