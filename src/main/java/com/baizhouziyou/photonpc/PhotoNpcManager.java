package com.baizhouziyou.photonpc;

import com.mojang.authlib.GameProfile;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.MarkerEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.network.packet.s2c.play.EntitiesDestroyS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityPassengersSetS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityPositionSyncS2CPacket;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityTrackerUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerListS2CPacket;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.World;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

public final class PhotoNpcManager {
    private static final AtomicInteger NEXT_ENTITY_ID = new AtomicInteger(Integer.MAX_VALUE - 1000);

    private final Map<String, PhotoNpc> npcs = new LinkedHashMap<>();

    public boolean contains(String name) {
        return npcs.containsKey(key(name));
    }

    public List<String> names() {
        return npcs.values().stream().map(PhotoNpc::name).toList();
    }

    public PhotoNpc create(String name, String skinName, GameProfile skinProfile, ServerPlayerEntity source) {
        // NPC 使用自己的随机 UUID，避免与皮肤原主人或在线玩家发生 UUID 冲突；
        // 只复制 textures 属性，因此显示名仍然是用户给 NPC 取的名字。
        GameProfile npcProfile = new GameProfile(UUID.randomUUID(), name);
        npcProfile.getProperties().putAll("textures", skinProfile.getProperties().get("textures"));

        PhotoNpc npc = new PhotoNpc(
                name,
                skinName,
                NEXT_ENTITY_ID.getAndDecrement(),
                NEXT_ENTITY_ID.getAndDecrement(),
                UUID.randomUUID(),
                npcProfile,
                source.getWorld().getRegistryKey(),
                source.getX(),
                source.getY(),
                source.getZ(),
                source.getYaw(),
                source.getPitch(),
                false
        );
        npcs.put(key(name), npc);

        MinecraftServer server = source.getServer();
        if (server != null) {
            showToWorld(npc, server);
        }
        return npc;
    }

    /**
     * @return -1 = NPC 不存在，0 = 状态没有变化，1 = 已修改
     */
    public int setSitting(String name, boolean sitting, MinecraftServer server) {
        String key = key(name);
        PhotoNpc npc = npcs.get(key);
        if (npc == null) {
            return -1;
        }
        if (npc.sitting() == sitting) {
            return 0;
        }

        PhotoNpc updated = npc.withSitting(sitting);
        npcs.put(key, updated);

        ServerWorld world = server.getWorld(updated.worldKey());
        if (world != null) {
            for (ServerPlayerEntity viewer : world.getPlayers()) {
                if (sitting) {
                    sendSit(updated, viewer);
                } else {
                    sendStand(updated, viewer);
                }
            }
        }
        return 1;
    }

    public boolean remove(String name, MinecraftServer server) {
        PhotoNpc npc = npcs.remove(key(name));
        if (npc == null) {
            return false;
        }
        ServerWorld world = server.getWorld(npc.worldKey());
        if (world != null) {
            EntitiesDestroyS2CPacket packet = new EntitiesDestroyS2CPacket(
                    new int[]{npc.entityId(), npc.seatEntityId()}
            );
            for (ServerPlayerEntity player : world.getPlayers()) {
                player.networkHandler.sendPacket(packet);
            }
        }
        return true;
    }

    public int removeAll(MinecraftServer server) {
        int count = npcs.size();
        if (count == 0) {
            return 0;
        }

        for (ServerWorld world : server.getWorlds()) {
            int[] ids = npcs.values().stream()
                    .filter(npc -> npc.worldKey().equals(world.getRegistryKey()))
                    .flatMapToInt(npc -> IntStream.of(npc.entityId(), npc.seatEntityId()))
                    .toArray();
            if (ids.length == 0) {
                continue;
            }
            EntitiesDestroyS2CPacket packet = new EntitiesDestroyS2CPacket(ids);
            for (ServerPlayerEntity player : world.getPlayers()) {
                player.networkHandler.sendPacket(packet);
            }
        }
        npcs.clear();
        return count;
    }

    public void syncTo(ServerPlayerEntity viewer) {
        for (PhotoNpc npc : npcs.values()) {
            if (npc.worldKey().equals(viewer.getWorld().getRegistryKey())) {
                sendSpawn(npc, viewer);
            }
        }
    }

    /**
     * 配置 reload 后刷新当前已坐下 NPC 的 packet-only 座椅位置。
     */
    public void refreshSittingOffsets(MinecraftServer server) {
        for (PhotoNpc npc : npcs.values()) {
            if (!npc.sitting()) {
                continue;
            }
            ServerWorld world = server.getWorld(npc.worldKey());
            if (world == null) {
                continue;
            }
            for (ServerPlayerEntity viewer : world.getPlayers()) {
                sendStand(npc, viewer);
                sendSit(npc, viewer);
            }
        }
    }

    private void showToWorld(PhotoNpc npc, MinecraftServer server) {
        ServerWorld world = server.getWorld(npc.worldKey());
        if (world == null) {
            return;
        }
        for (ServerPlayerEntity player : world.getPlayers()) {
            sendSpawn(npc, player);
        }
    }

    private void sendSpawn(PhotoNpc npc, ServerPlayerEntity viewer) {
        MinecraftServer server = viewer.getServer();
        if (server == null) {
            return;
        }
        ServerWorld world = server.getWorld(npc.worldKey());
        if (world == null) {
            return;
        }

        // PlayerListS2CPacket 的公开构造器只接受真实 ServerPlayerEntity，
        // 但 Entry 本身有公开构造器。先建立一个空包，再由极小 Mixin 写入自定义 Entry，
        // 可以完全避免给 NPC 制造假的 socket/networkHandler。
        EnumSet<PlayerListS2CPacket.Action> actions = EnumSet.of(
                PlayerListS2CPacket.Action.ADD_PLAYER,
                PlayerListS2CPacket.Action.UPDATE_GAME_MODE,
                PlayerListS2CPacket.Action.UPDATE_LISTED,
                PlayerListS2CPacket.Action.UPDATE_LATENCY,
                PlayerListS2CPacket.Action.UPDATE_DISPLAY_NAME,
                PlayerListS2CPacket.Action.UPDATE_LIST_ORDER,
                PlayerListS2CPacket.Action.UPDATE_HAT
        );
        PlayerListS2CPacket playerInfo = new PlayerListS2CPacket(
                actions,
                List.<ServerPlayerEntity>of()
        );
        PlayerListS2CPacket.Entry entry = new PlayerListS2CPacket.Entry(
                npc.profile().getId(),
                npc.profile(),
                false,
                0,
                GameMode.SURVIVAL,
                null,
                true,
                0,
                null
        );
        ((PlayerListPacketAccess) (Object) playerInfo).photonpc$setEntries(List.of(entry));
        viewer.networkHandler.sendPacket(playerInfo);

        viewer.networkHandler.sendPacket(new EntitySpawnS2CPacket(
                npc.entityId(),
                npc.profile().getId(),
                npc.x(),
                npc.y(),
                npc.z(),
                npc.pitch(),
                npc.yaw(),
                EntityType.PLAYER,
                0,
                Vec3d.ZERO,
                npc.yaw()
        ));

        // 用原版 ServerPlayerEntity 的 DataTracker 生成正确 metadata，
        // 这里只创建临时 Java 对象，不加入服务器世界或玩家列表。
        PhotoNpcPlayer trackerPlayer = new PhotoNpcPlayer(server, world, npc.profile());
        List<DataTracker.SerializedEntry<?>> changed = trackerPlayer.getDataTracker().getChangedEntries();
        if (changed != null && !changed.isEmpty()) {
            viewer.networkHandler.sendPacket(new EntityTrackerUpdateS2CPacket(npc.entityId(), changed));
        }

        if (npc.sitting()) {
            sendSit(npc, viewer);
        }
    }

    private void sendSit(PhotoNpc npc, ServerPlayerEntity viewer) {
        MinecraftServer server = viewer.getServer();
        if (server == null) {
            return;
        }
        ServerWorld world = server.getWorld(npc.worldKey());
        if (world == null) {
            return;
        }

        ArmorStandEntity seat = createSeat(npc, world);

        viewer.networkHandler.sendPacket(new EntitySpawnS2CPacket(
                seat.getId(),
                seat.getUuid(),
                seat.getX(),
                seat.getY(),
                seat.getZ(),
                seat.getPitch(),
                seat.getYaw(),
                EntityType.ARMOR_STAND,
                0,
                Vec3d.ZERO,
                seat.getYaw()
        ));

        List<DataTracker.SerializedEntry<?>> seatChanged = seat.getDataTracker().getChangedEntries();
        if (seatChanged != null && !seatChanged.isEmpty()) {
            viewer.networkHandler.sendPacket(new EntityTrackerUpdateS2CPacket(seat.getId(), seatChanged));
        }

        // EntityPassengersSetS2CPacket 只关心乘客的实体 ID。
        // 使用一个不会加入世界的 MarkerEntity 作为占位即可，不需要真实 ServerPlayerEntity。
        MarkerEntity passengerStub = new MarkerEntity(EntityType.MARKER, world);
        passengerStub.setId(npc.entityId());
        if (!passengerStub.startRiding(seat, true)) {
            PhotoNpcCommands.LOGGER.warn("Failed to build sitting passenger relation for PhotoNPC {}", npc.name());
            return;
        }

        viewer.networkHandler.sendPacket(new EntityPassengersSetS2CPacket(seat));
    }

    private void sendStand(PhotoNpc npc, ServerPlayerEntity viewer) {
        MinecraftServer server = viewer.getServer();
        if (server == null) {
            return;
        }
        ServerWorld world = server.getWorld(npc.worldKey());
        if (world == null) {
            return;
        }

        // 先发送“座椅没有乘客”，让客户端解除骑乘关系，再移除座椅。
        ArmorStandEntity emptySeat = createSeat(npc, world);
        viewer.networkHandler.sendPacket(new EntityPassengersSetS2CPacket(emptySeat));
        viewer.networkHandler.sendPacket(new EntitiesDestroyS2CPacket(new int[]{npc.seatEntityId()}));

        // 解除骑乘后把 NPC 精确恢复到最初生成时的位置和朝向。
        MarkerEntity positionStub = new MarkerEntity(EntityType.MARKER, world);
        positionStub.setId(npc.entityId());
        positionStub.refreshPositionAndAngles(
                npc.x(),
                npc.y(),
                npc.z(),
                npc.yaw(),
                npc.pitch()
        );
        viewer.networkHandler.sendPacket(EntityPositionSyncS2CPacket.create(positionStub));
    }

    private ArmorStandEntity createSeat(PhotoNpc npc, ServerWorld world) {
        ArmorStandEntity seat = new ArmorStandEntity(
                world,
                npc.x(),
                npc.y() + PhotoNpcCommands.getConfig().sittingYOffset,
                npc.z()
        );
        seat.setId(npc.seatEntityId());
        seat.setUuid(npc.seatUuid());
        seat.setYaw(npc.yaw());
        seat.setPitch(0.0F);
        seat.setInvisible(true);
        seat.setNoGravity(true);
        seat.setSilent(true);
        return seat;
    }

    public interface PlayerListPacketAccess {
        void photonpc$setEntries(List<PlayerListS2CPacket.Entry> entries);
    }

    private record PhotoNpc(
            String name,
            String skinName,
            int entityId,
            int seatEntityId,
            UUID seatUuid,
            GameProfile profile,
            RegistryKey<World> worldKey,
            double x,
            double y,
            double z,
            float yaw,
            float pitch,
            boolean sitting
    ) {
        private PhotoNpc withSitting(boolean sitting) {
            return new PhotoNpc(
                    name,
                    skinName,
                    entityId,
                    seatEntityId,
                    seatUuid,
                    profile,
                    worldKey,
                    x,
                    y,
                    z,
                    yaw,
                    pitch,
                    sitting
            );
        }
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }
}
