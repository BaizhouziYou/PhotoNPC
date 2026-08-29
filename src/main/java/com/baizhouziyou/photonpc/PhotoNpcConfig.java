package com.baizhouziyou.photonpc;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

public final class PhotoNpcConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("photonpc.json");

    /**
     * 留空 = Mojang。
     * 可填写 Blessing Skin 站点根地址或完整 /api/yggdrasil 地址。
     */
    public String blessingSkinServer = "";

    /**
     * PhotoNPC 坐下时，packet-only 座椅相对 NPC 原始 Y 坐标的偏移量。
     * 默认 -1.0，与 0.1.5 的固定坐姿高度一致。
     */
    public double sittingYOffset = -1.0D;

    public static PhotoNpcConfig load() throws IOException {
        if (Files.notExists(CONFIG_PATH)) {
            PhotoNpcConfig config = new PhotoNpcConfig();
            save(config);
            return config;
        }

        try (Reader reader = Files.newBufferedReader(CONFIG_PATH)) {
            PhotoNpcConfig config;
            try {
                config = GSON.fromJson(reader, PhotoNpcConfig.class);
            } catch (JsonParseException e) {
                throw new IOException("photonpc.json 不是有效的 JSON：" + e.getMessage(), e);
            }

            if (config == null) {
                config = new PhotoNpcConfig();
            }
            if (config.blessingSkinServer == null) {
                config.blessingSkinServer = "";
            }
            config.validate();
            // 重新写回配置，使旧版配置文件自动补上新增字段。
            save(config);
            return config;
        }
    }

    private static void save(PhotoNpcConfig config) throws IOException {
        Files.createDirectories(CONFIG_PATH.getParent());
        try (Writer writer = Files.newBufferedWriter(CONFIG_PATH)) {
            GSON.toJson(config, writer);
        }
    }

    private void validate() throws IOException {
        if (!Double.isFinite(sittingYOffset)) {
            throw new IOException("sittingYOffset 必须是有限数字：" + sittingYOffset);
        }

        if (!usesBlessingSkin()) {
            return;
        }

        final URI uri;
        try {
            uri = URI.create(yggdrasilBaseUrl());
        } catch (IllegalArgumentException e) {
            throw new IOException("blessingSkinServer 不是有效 URL：" + blessingSkinServer, e);
        }

        String scheme = uri.getScheme();
        if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))) {
            throw new IOException("blessingSkinServer 只支持 http/https：" + blessingSkinServer);
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new IOException("blessingSkinServer 缺少有效主机名：" + blessingSkinServer);
        }
    }

    public boolean usesBlessingSkin() {
        return !blessingSkinServer.trim().isEmpty();
    }

    public String yggdrasilBaseUrl() {
        String base = blessingSkinServer.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        if (base.endsWith("/api/yggdrasil")) {
            return base;
        }
        return base + "/api/yggdrasil";
    }
}
