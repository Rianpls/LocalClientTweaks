package com.rianpls.localclienttweaks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;

import java.util.Locale;
import java.util.UUID;

public final class EntityResolver {
    private EntityResolver() {
    }

    public static ResolvedTarget resolve(MinecraftClient client, String token) {
        if (client == null || token == null || token.isBlank()) {
            return null;
        }

        if ("@crosshair".equalsIgnoreCase(token)) {
            Entity target = client.targetedEntity;
            if (target != null) {
                return fromEntity(target);
            }
            return null;
        }

        if (client.world != null) {
            Entity byUuidEntity = tryResolveEntityByUuid(client, token);
            if (byUuidEntity != null) {
                return fromEntity(byUuidEntity);
            }

            Entity byIdEntity = tryResolveEntityById(client, token);
            if (byIdEntity != null) {
                return fromEntity(byIdEntity);
            }
        }

        PlayerListEntry byUuidPlayer = tryResolvePlayerByUuid(client, token);
        if (byUuidPlayer != null) {
            return fromPlayerEntry(byUuidPlayer);
        }

        PlayerListEntry byNamePlayer = tryResolvePlayerByName(client, token);
        if (byNamePlayer != null) {
            return fromPlayerEntry(byNamePlayer);
        }

        if (client.world != null) {
            String lower = token.toLowerCase(Locale.ROOT);
            Entity fuzzy = null;

            for (Entity entity : client.world.getEntities()) {
                String plainName = entity.getName().getString();
                String displayName = entity.getDisplayName().getString();

                if (plainName.equalsIgnoreCase(token) || displayName.equalsIgnoreCase(token)) {
                    return fromEntity(entity);
                }

                if (fuzzy == null && (plainName.toLowerCase(Locale.ROOT).contains(lower)
                    || displayName.toLowerCase(Locale.ROOT).contains(lower))) {
                    fuzzy = entity;
                }
            }

            if (fuzzy != null) {
                return fromEntity(fuzzy);
            }
        }

        try {
            UUID uuid = UUID.fromString(token);
            return new ResolvedTarget(uuid, Text.literal(uuid.toString()), null);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static Entity tryResolveEntityByUuid(MinecraftClient client, String token) {
        try {
            UUID uuid = UUID.fromString(token);
            return client.world.getEntity(uuid);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static Entity tryResolveEntityById(MinecraftClient client, String token) {
        try {
            int entityId = Integer.parseInt(token);
            return client.world.getEntityById(entityId);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static PlayerListEntry tryResolvePlayerByUuid(MinecraftClient client, String token) {
        if (client.getNetworkHandler() == null) {
            return null;
        }

        try {
            UUID uuid = UUID.fromString(token);
            return client.getNetworkHandler().getPlayerListEntry(uuid);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static PlayerListEntry tryResolvePlayerByName(MinecraftClient client, String token) {
        if (client.getNetworkHandler() == null) {
            return null;
        }

        return client.getNetworkHandler().getPlayerListEntry(token);
    }

    private static ResolvedTarget fromEntity(Entity entity) {
        // getName() is not touched by our display-name override, so this stays
        // the target's real name even when re-targeting an already-renamed entity.
        return new ResolvedTarget(entity.getUuid(), entity.getDisplayName().copy(), entity.getName().getString());
    }

    private static ResolvedTarget fromPlayerEntry(PlayerListEntry entry) {
        String name = entry.getProfile().getName();
        return new ResolvedTarget(entry.getProfile().getId(), Text.literal(name), name);
    }

    /** {@code plainName} is the target's real (un-overridden) name, null when unknown. */
    public record ResolvedTarget(UUID uuid, Text feedbackName, String plainName) {
    }
}
