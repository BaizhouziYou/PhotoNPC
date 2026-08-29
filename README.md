# PhotoNPC

[中文](#中文) · [English](#english)

---

## 中文

PhotoNPC 是一个面向 **Minecraft Fabric 1.21.4** 的最小服务端合照 NPC Mod。

**作者：BaiZhouziYou**  
**许可证：MIT**

### 设计目标

- 仅服务端安装，客户端无需安装 PhotoNPC。
- NPC 只用于静态展示和合照，不是真实玩家，不参与 AI、背包、红石等逻辑。
- 默认从 Mojang API 获取玩家 GameProfile 和皮肤。
- 配置 Blessing Skin 服务地址后，改用对应的 Yggdrasil API。
- 支持 `/photonpc reload`，无需重启服务器即可重读皮肤源与坐姿 Y 偏移。
- `sit`、`stand`、`remove` 的 NPC 名称参数支持动态 Tab 补全。
- NPC 不持久化，服务器重启后自动消失。

### 命令

```mcfunction
/photonpc spawn <name>
/photonpc spawn <name> <skin>
/photonpc sit <name>
/photonpc stand <name>
/photonpc remove <name>
/photonpc removeall
/photonpc reload
```

所有命令默认要求 Minecraft **权限等级 2**。

#### 示例

```mcfunction
/photonpc spawn Steve
```

NPC 名和皮肤查询名都为 `Steve`，默认使用 Mojang API。

```mcfunction
/photonpc spawn Mutsumi "若叶睦"
```

NPC 显示/管理名为 `Mutsumi`，皮肤查询角色名为 `若叶睦`。

NPC 会生成在命令执行者当前位置，并使用执行者当前的 yaw/pitch 朝向。

让 NPC 坐下：

```mcfunction
/photonpc sit Mutsumi
```

让 NPC 恢复站立：

```mcfunction
/photonpc stand Mutsumi
```

坐姿通过仅发送给客户端的数据包座椅实现，不会在服务端世界里真正生成盔甲架实体。

### 配置

首次启动后生成：

```text
config/photonpc.json
```

默认配置：

```json
{
  "blessingSkinServer": "",
  "sittingYOffset": -1.0
}
```

`sittingYOffset` 控制 `/photonpc sit` 使用的 packet-only 座椅相对 NPC 原始 Y 坐标的偏移量。默认 `-1.0`：

```json
{
  "sittingYOffset": -1.0
}
```

数值调大时坐姿会更高，数值调小时坐姿会更低。修改后执行 `/photonpc reload` 即可，当前已经坐下的 NPC 也会立即刷新高度。

`blessingSkinServer` 留空时使用 Mojang：

```text
api.mojang.com
sessionserver.mojang.com
```

使用 Blessing Skin：

```json
{
  "blessingSkinServer": "https://skin.example.com"
}
```

也可以直接填写 Yggdrasil 根地址：

```json
{
  "blessingSkinServer": "https://skin.example.com/api/yggdrasil"
}
```

修改配置后执行：

```mcfunction
/photonpc reload
```

新的皮肤源配置会立即用于**之后生成的 NPC**；已经生成的 NPC 不会因为 reload 自动更换皮肤。`sittingYOffset` 则会在 reload 后立即应用到当前已坐下的 NPC。

### 构建环境

- Minecraft 1.21.4
- Java 21
- Yarn 1.21.4+build.8
- Fabric Loader 0.16.10
- Fabric API 0.119.2+1.21.4
- Fabric Loom 1.10.5

构建：

```bash
gradle build
```

产物位于：

```text
build/libs/
```

仓库中的 GitHub Actions 工作流也可以自动完成构建。

### 实现方式

PhotoNPC 通过服务端向客户端发送原版玩家相关数据包来显示 NPC，不会把 NPC 加入服务端真实玩家或实体列表。

为避免 `PlayerListS2CPacket` 强依赖真实 `ServerPlayerEntity.networkHandler`，项目只使用一个极小的 Mixin，将构造好的 `PlayerListS2CPacket.Entry` 写入数据包。NPC 不会创建假的网络连接。

由于 NPC 是 packet-only：

- 已在线且处于同一维度的玩家会立即收到 NPC。
- 新加入的玩家会同步当前维度中的 NPC。
- 玩家切换维度后会重新同步目标维度中的 NPC。
- NPC 不会受伤、移动、被保存，也不会进入真实玩家列表。
- `/photonpc sit` 会给客户端发送一个不可见的 packet-only 座椅并让 NPC 骑乘它，从而使用原版玩家坐姿；`/photonpc stand` 会解除骑乘并恢复原位置。

### Blessing Skin 与纯原版客户端

`blessingSkinServer` 模式会从 Blessing Skin 的 Yggdrasil API 查询角色和 `textures`。

但 PhotoNPC **无法替 Mojang 为自建皮肤材质签名**，因此：

- **Mojang 模式：** 纯原版客户端可直接显示皮肤。
- **Blessing Skin 模式：** 如果客户端已经通过 authlib-injector、CustomSkinLoader 等方式信任或加载对应皮肤站，可以正常显示。
- **完全原版客户端 + 自建 Blessing Skin 皮肤：** 不保证能够显示。若要保证显示，需要额外引入可生成 Mojang 可接受材质签名的服务流程。

PhotoNPC 本身始终只需要安装在服务端。

### 许可证

本项目使用 **MIT License**。许可证正文由项目仓库中的 MIT License 文件维护。

---

## English

PhotoNPC is a minimal **server-side photo NPC mod for Minecraft Fabric 1.21.4**.

**Author: BaiZhouziYou**  
**License: MIT**

### Goals

- Server-side installation only; clients do not need PhotoNPC.
- NPCs are intended only for static display and screenshots/group photos.
- NPCs are not real players and do not participate in AI, inventory, redstone, or normal player logic.
- Mojang APIs are used for GameProfile and skin lookup by default.
- A Blessing Skin server can be configured as an alternative Yggdrasil profile source.
- `/photonpc reload` reloads the configuration without restarting the server.
- NPC name arguments for `sit`, `stand`, and `remove` support dynamic Tab completion.
- NPCs are not persistent and disappear after a server restart.

### Commands

```mcfunction
/photonpc spawn <name>
/photonpc spawn <name> <skin>
/photonpc sit <name>
/photonpc stand <name>
/photonpc remove <name>
/photonpc removeall
/photonpc reload
```

All commands require Minecraft **permission level 2** by default.

#### Examples

```mcfunction
/photonpc spawn Steve
```

Both the NPC name and skin lookup name are `Steve`. Mojang is used by default.

```mcfunction
/photonpc spawn Mutsumi "若叶睦"
```

The NPC display/management name is `Mutsumi`, while `若叶睦` is used as the profile lookup name.

The NPC is spawned at the command executor's current position and uses the executor's current yaw/pitch orientation.

Make an NPC sit:

```mcfunction
/photonpc sit Mutsumi
```

Make it stand again:

```mcfunction
/photonpc stand Mutsumi
```

The sitting pose is implemented with a packet-only invisible seat. No real armor stand is spawned into the server world.

### Configuration

On first launch, PhotoNPC creates:

```text
config/photonpc.json
```

Default configuration:

```json
{
  "blessingSkinServer": "",
  "sittingYOffset": -1.0
}
```

`sittingYOffset` controls the Y offset of the packet-only seat used by `/photonpc sit` relative to the NPC's original Y coordinate. The default is `-1.0`:

```json
{
  "sittingYOffset": -1.0
}
```

Increase the value to make the sitting pose higher, or decrease it to make the pose lower. Run `/photonpc reload` after editing it; NPCs that are already sitting are refreshed immediately.

When `blessingSkinServer` is empty, Mojang services are used:

```text
api.mojang.com
sessionserver.mojang.com
```

To use Blessing Skin:

```json
{
  "blessingSkinServer": "https://skin.example.com"
}
```

A complete Yggdrasil root URL is also accepted:

```json
{
  "blessingSkinServer": "https://skin.example.com/api/yggdrasil"
}
```

After editing the configuration, run:

```mcfunction
/photonpc reload
```

The new configuration applies immediately to **newly spawned NPCs**. Existing NPCs are not automatically re-skinned by a reload.

### Build Environment

- Minecraft 1.21.4
- Java 21
- Yarn 1.21.4+build.8
- Fabric Loader 0.16.10
- Fabric API 0.119.2+1.21.4
- Fabric Loom 1.10.5

Build with:

```bash
gradle build
```

Build artifacts are written to:

```text
build/libs/
```

The GitHub repository can use its own Actions workflow for automated builds. The distributed source archive intentionally does not include a `.github` directory.

### Implementation

PhotoNPC displays NPCs by sending vanilla player-related packets from the server to clients. NPCs are not inserted into the server's real player or entity lists.

To avoid the normal `PlayerListS2CPacket` dependency on a real `ServerPlayerEntity.networkHandler`, the project uses one very small Mixin to insert a constructed `PlayerListS2CPacket.Entry` into the packet. No fake network connection is created.

Because NPCs are packet-only:

- Online players in the same dimension receive newly spawned NPCs immediately.
- Newly joined players receive NPCs in their current dimension.
- Players switching dimensions are re-synchronized with NPCs in the destination dimension.
- NPCs cannot be damaged, moved, saved, or added to the real player list.

### Blessing Skin and Vanilla Clients

When `blessingSkinServer` is configured, PhotoNPC queries the Blessing Skin Yggdrasil API for profiles and `textures`.

However, PhotoNPC **cannot create Mojang signatures for self-hosted skin textures**. Therefore:

- **Mojang mode:** works directly with fully vanilla clients.
- **Blessing Skin mode:** works when clients already trust or load the skin server through solutions such as authlib-injector or CustomSkinLoader.
- **Fully vanilla clients + self-hosted Blessing Skin textures:** skin rendering is not guaranteed. A separate service capable of producing Mojang-accepted signed texture data would be required for guaranteed vanilla-client rendering.

PhotoNPC itself remains server-side only in all modes.

### License

PhotoNPC is licensed under the **MIT License**. The full license text is maintained in the repository's MIT License file.


## 变更记录 / Changelog

### 0.1.4

- 修复玩家连接时因 `PlayerListPacketAccess` 位于 Mixin 包内而触发的 `IllegalClassLoadError`。
- Fix `IllegalClassLoadError` on player join by moving `PlayerListPacketAccess` outside the configured Mixin package.
- GitHub Actions 构建产物不再上传 `-sources.jar`。
- GitHub Actions no longer uploads `-sources.jar` as the runtime artifact.

## 0.1.4

- Fixed the runtime Mixin package loading issue introduced in 0.1.0.
- Moved `PlayerListPacketAccess` out of the Mixin package and into the main package.
- This also makes mobile Git clients less likely to miss a newly-created nested source directory during commit.

## 0.1.4 中文说明

- 修复 0.1.0 中 `PlayerListPacketAccess` 位于 Mixin 包导致的运行时加载问题。
- 将 `PlayerListPacketAccess` 移至主包 `com.baizhouziyou.photonpc`。
- 同时减少移动端 Git 客户端漏提交新增嵌套源码目录的概率。
