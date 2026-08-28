package com.baizhouziyou.photonpc.mixin;

import net.minecraft.network.packet.s2c.play.PlayerListS2CPacket;

import java.util.List;

public interface PlayerListPacketAccess {
    void photonpc$setEntries(List<PlayerListS2CPacket.Entry> entries);
}
