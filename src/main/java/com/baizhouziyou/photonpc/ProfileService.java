package com.baizhouziyou.photonpc;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public final class ProfileService {
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(REQUEST_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public CompletableFuture<GameProfile> resolve(String skinName, PhotoNpcConfig config) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return config.usesBlessingSkin()
                        ? resolveBlessingSkin(skinName, config.yggdrasilBaseUrl())
                        : resolveMojang(skinName);
            } catch (Exception e) {
                throw new CompletionException(e);
            }
        });
    }

    private GameProfile resolveMojang(String username) throws IOException, InterruptedException {
        String encoded = URLEncoder.encode(username, StandardCharsets.UTF_8);
        HttpRequest profileRequest = HttpRequest.newBuilder()
                .uri(URI.create("https://api.mojang.com/users/profiles/minecraft/" + encoded))
                .timeout(REQUEST_TIMEOUT)
                .GET()
                .build();

        HttpResponse<String> profileResponse = httpClient.send(profileRequest, HttpResponse.BodyHandlers.ofString());
        if (profileResponse.statusCode() == 204 || profileResponse.statusCode() == 404) {
            throw new IOException("Mojang 中不存在玩家：" + username);
        }
        ensureSuccess(profileResponse, "Mojang Profile API");

        JsonObject basic = JsonParser.parseString(profileResponse.body()).getAsJsonObject();
        String id = requiredString(basic, "id");
        return querySessionProfile(
                "https://sessionserver.mojang.com/session/minecraft/profile/" + id + "?unsigned=false",
                "Mojang Session Server"
        );
    }

    private GameProfile resolveBlessingSkin(String username, String yggdrasilBase) throws IOException, InterruptedException {
        JsonArray requestBody = new JsonArray();
        requestBody.add(username);

        HttpRequest profileRequest = HttpRequest.newBuilder()
                .uri(URI.create(yggdrasilBase + "/api/profiles/minecraft"))
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody.toString()))
                .build();

        HttpResponse<String> profileResponse = httpClient.send(profileRequest, HttpResponse.BodyHandlers.ofString());
        ensureSuccess(profileResponse, "Blessing Skin Profile API");

        JsonElement parsed = JsonParser.parseString(profileResponse.body());
        if (!parsed.isJsonArray() || parsed.getAsJsonArray().isEmpty()) {
            throw new IOException("Blessing Skin 中不存在角色：" + username);
        }

        JsonObject basic = parsed.getAsJsonArray().get(0).getAsJsonObject();
        String id = requiredString(basic, "id");
        return querySessionProfile(
                yggdrasilBase + "/sessionserver/session/minecraft/profile/" + id + "?unsigned=false",
                "Blessing Skin Session Server"
        );
    }

    private GameProfile querySessionProfile(String url, String sourceName) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .GET()
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        ensureSuccess(response, sourceName);

        JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
        UUID uuid = parseUuid(requiredString(json, "id"));
        String name = requiredString(json, "name");
        GameProfile gameProfile = new GameProfile(uuid, name);

        if (json.has("properties") && json.get("properties").isJsonArray()) {
            for (JsonElement element : json.getAsJsonArray("properties")) {
                JsonObject propertyJson = element.getAsJsonObject();
                String propertyName = requiredString(propertyJson, "name");
                String value = requiredString(propertyJson, "value");
                String signature = propertyJson.has("signature") && !propertyJson.get("signature").isJsonNull()
                        ? propertyJson.get("signature").getAsString()
                        : null;

                Property property = signature == null
                        ? new Property(propertyName, value)
                        : new Property(propertyName, value, signature);
                gameProfile.getProperties().put(propertyName, property);
            }
        }

        return gameProfile;
    }

    private static void ensureSuccess(HttpResponse<String> response, String source) throws IOException {
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException(source + " 返回 HTTP " + response.statusCode());
        }
    }

    private static String requiredString(JsonObject object, String key) throws IOException {
        if (!object.has(key) || object.get(key).isJsonNull()) {
            throw new IOException("Profile 响应缺少字段：" + key);
        }
        return object.get(key).getAsString();
    }

    private static UUID parseUuid(String raw) {
        String value = raw.replace("-", "");
        if (value.length() != 32) {
            return UUID.fromString(raw);
        }
        return UUID.fromString(
                value.substring(0, 8) + "-" +
                        value.substring(8, 12) + "-" +
                        value.substring(12, 16) + "-" +
                        value.substring(16, 20) + "-" +
                        value.substring(20)
        );
    }
}
