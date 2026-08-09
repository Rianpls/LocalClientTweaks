package com.rianpls.localclienttweaks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.scoreboard.Team;
import net.minecraft.text.Text;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class NicknameService {
    // The mod's own chat output (command feedback, /lct list, notifications)
    // goes through the same ChatHud hook as everything else; without this
    // guard, replacement rules would rewrite their own confirmation messages
    // ("Rule added: word → x" turning into "Rule added: x → x").
    private static final ThreadLocal<Boolean> SUPPRESS_REPLACEMENTS = ThreadLocal.withInitial(() -> false);

    private NicknameService() {
    }

    /** Runs the action with chat replacements disabled on this thread. */
    public static void withReplacementsSuppressed(Runnable action) {
        boolean previous = SUPPRESS_REPLACEMENTS.get();
        SUPPRESS_REPLACEMENTS.set(true);
        try {
            action.run();
        } finally {
            SUPPRESS_REPLACEMENTS.set(previous);
        }
    }

    @Nullable
    public static Text getNickname(UUID uuid) {
        ModState state = LocalClientTweaksClient.getState();
        if (state == null) {
            return null;
        }
        return state.getNickname(uuid);
    }

    @Nullable
    public static Text getEntityDisplayNameOverride(Entity entity) {
        // Overrides are render-side only: the integrated server shares these
        // classes, and server-generated text (death messages, /say) must keep
        // real names — especially on LAN, where it is sent to other players.
        World world = entity.getWorld();
        if (world == null || !world.isClient()) {
            return null;
        }

        UUID uuid = entity.getUuid();

        Text headFullName = getHeadFullName(uuid);
        if (headFullName != null) {
            return headFullName.copy();
        }

        Text nickname = getNickname(uuid);
        if (nickname != null) {
            return Team.decorateName(entity.getScoreboardTeam(), nickname.copy());
        }

        return null;
    }

    public static Text applyToPlayerListName(PlayerListEntry entry, Text renderedName) {
        Text tabFullName = getTabFullName(entry.getProfile().getId());
        if (tabFullName != null) {
            return tabFullName.copy();
        }

        Text nickname = getNickname(entry.getProfile().getId());
        if (nickname == null) {
            return renderedName;
        }

        String vanillaName = entry.getProfile().getName();
        return StyledTextReplacer.replaceAll(renderedName,
            List.of(new ReplacementRule.Literal(vanillaName, nickname, true)));
    }

    public static Text applyToChatMessage(Text message) {
        if (SUPPRESS_REPLACEMENTS.get()) {
            return message;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) {
            return message;
        }

        List<ReplacementRule> rules = new ArrayList<>();

        if (client.getNetworkHandler() != null) {
            for (PlayerListEntry entry : client.getNetworkHandler().getPlayerList()) {
                UUID uuid = entry.getProfile().getId();
                Text nickname = getNickname(uuid);
                if (nickname == null) {
                    continue;
                }

                Set<String> needles = new LinkedHashSet<>();
                String profileName = entry.getProfile().getName();
                if (!profileName.isBlank()) {
                    needles.add(profileName);
                }

                Text listDisplayName = entry.getDisplayName();
                if (listDisplayName != null && !listDisplayName.getString().isBlank()) {
                    needles.add(listDisplayName.getString());
                }

                if (client.world != null) {
                    PlayerEntity player = client.world.getPlayerByUuid(uuid);
                    if (player != null) {
                        String teamDecorated = Team.decorateName(player.getScoreboardTeam(), Text.literal(profileName)).getString();
                        if (!teamDecorated.isBlank()) {
                            needles.add(teamDecorated);
                        }
                    }
                }

                for (String needle : needles) {
                    rules.add(new ReplacementRule.Literal(needle, nickname, true));
                }
            }
        }

        ModState state = LocalClientTweaksClient.getState();
        if (state != null) {
            for (ChatRule rule : state.getChatRules()) {
                rules.add(rule.toReplacementRule());
            }
        }

        if (rules.isEmpty()) {
            return message;
        }

        return StyledTextReplacer.replaceAll(message, rules);
    }

    public static Set<String> collectTargetSuggestions(MinecraftClient client) {
        Set<String> out = new LinkedHashSet<>();
        out.add("@crosshair");

        if (client == null) {
            return out;
        }

        if (client.getNetworkHandler() != null) {
            for (PlayerListEntry entry : client.getNetworkHandler().getPlayerList()) {
                String profileName = entry.getProfile().getName();
                if (!profileName.isBlank()) {
                    out.add(profileName);
                }
            }
        }

        return out;
    }

    @Nullable
    public static Text getHeadFullName(UUID uuid) {
        ModState state = LocalClientTweaksClient.getState();
        if (state == null) {
            return null;
        }
        return state.getHeadFullName(uuid);
    }

    @Nullable
    public static Text getTabFullName(UUID uuid) {
        ModState state = LocalClientTweaksClient.getState();
        if (state == null) {
            return null;
        }
        return state.getTabFullName(uuid);
    }
}
