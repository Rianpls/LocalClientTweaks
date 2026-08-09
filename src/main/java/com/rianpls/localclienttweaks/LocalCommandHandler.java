package com.rianpls.localclienttweaks;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.regex.PatternSyntaxException;

public final class LocalCommandHandler {
    private static final String USAGE = "Commands: /lct chat <text> | nick <target> <name> | headnick | tabnick | reset <target> | resetall | list | replace | notify | entitycopy";

    private LocalCommandHandler() {
    }

    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register(LocalCommandHandler::registerCommands);
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (!world.isClient() || !Screen.hasShiftDown()) {
                return ActionResult.PASS;
            }

            ModState state = LocalClientTweaksClient.getState();
            if (state == null || !state.isCopyEntityNameOnShiftClick()) {
                return ActionResult.PASS;
            }

            // Only with an empty hand, so shift-use interactions (chests on
            // donkeys, saddles, etc.) keep working.
            if (!player.getStackInHand(hand).isEmpty()) {
                return ActionResult.PASS;
            }

            // Copying a generic type name ("Pig", "Falling Sand") is useless:
            // only players, name-tagged entities and our own renames qualify.
            if (!(entity instanceof PlayerEntity) && !entity.hasCustomName()
                && NicknameService.getEntityDisplayNameOverride(entity) == null) {
                return ActionResult.PASS;
            }

            copyEntityName(entity, Screen.hasControlDown());
            return ActionResult.FAIL;
        });
    }

    /**
     * Renders a legacy-formatted message locally. Shared by the Brigadier
     * {@code /lct chat} command and the raw-input hook in ChatScreenMixin.
     */
    public static boolean showLocalChatMessage(String rawMessage) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.inGameHud == null) {
            return false;
        }

        client.inGameHud.getChatHud().addMessage(LegacyFormatting.parse(rawMessage));
        return true;
    }

    private static void registerCommands(CommandDispatcher<FabricClientCommandSource> dispatcher, net.minecraft.command.CommandRegistryAccess registryAccess) {
        LiteralArgumentBuilder<FabricClientCommandSource> root = ClientCommandManager.literal(LocalCommandNames.ROOT);

        root.then(ClientCommandManager.literal(LocalCommandNames.SUB_CHAT)
            .then(ClientCommandManager.argument("message", StringArgumentType.greedyString())
                .executes(context -> executeLocalChat(context.getSource(), StringArgumentType.getString(context, "message"))))
            .executes(context -> {
                error(context.getSource(), Text.literal("Usage: /lct chat <message>"));
                return 0;
            }));

        // Every intermediate node needs an executes(): a client command that
        // parses without one raises "unknown command", which Fabric forwards
        // to the server — leaking half-typed /lct input to server logs.
        root.then(ClientCommandManager.literal(LocalCommandNames.SUB_NICK)
            .then(ClientCommandManager.argument("target", TokenArgumentType.token())
                .suggests(LocalCommandHandler::suggestTargets)
                .then(ClientCommandManager.argument("newName", StringArgumentType.greedyString())
                    .executes(context -> executeNicknameChange(
                        context,
                        TokenArgumentType.getToken(context, "target"),
                        StringArgumentType.getString(context, "newName")
                    )))
                .executes(context -> usageError(context.getSource(), "Usage: /lct nick <target> <name>")))
            .executes(context -> usageError(context.getSource(), "Usage: /lct nick <target> <name>")));

        root.then(ClientCommandManager.literal(LocalCommandNames.SUB_HEAD_NICK)
            .then(ClientCommandManager.argument("target", TokenArgumentType.token())
                .suggests(LocalCommandHandler::suggestTargets)
                .then(ClientCommandManager.argument("newFullName", StringArgumentType.greedyString())
                    .executes(context -> executeHeadNicknameChange(
                        context,
                        TokenArgumentType.getToken(context, "target"),
                        StringArgumentType.getString(context, "newFullName")
                    )))
                .executes(context -> usageError(context.getSource(), "Usage: /lct headnick <target> <name>")))
            .executes(context -> usageError(context.getSource(), "Usage: /lct headnick <target> <name>")));

        root.then(ClientCommandManager.literal(LocalCommandNames.SUB_TAB_NICK)
            .then(ClientCommandManager.argument("target", TokenArgumentType.token())
                .suggests(LocalCommandHandler::suggestTargets)
                .then(ClientCommandManager.argument("newFullName", StringArgumentType.greedyString())
                    .executes(context -> executeTabNicknameChange(
                        context,
                        TokenArgumentType.getToken(context, "target"),
                        StringArgumentType.getString(context, "newFullName")
                    )))
                .executes(context -> usageError(context.getSource(), "Usage: /lct tabnick <target> <name>")))
            .executes(context -> usageError(context.getSource(), "Usage: /lct tabnick <target> <name>")));

        root.then(ClientCommandManager.literal(LocalCommandNames.SUB_RESET)
            .then(ClientCommandManager.argument("target", TokenArgumentType.token())
                .suggests(LocalCommandHandler::suggestTargets)
                .executes(context -> executeNicknameReset(
                    context,
                    TokenArgumentType.getToken(context, "target")
                )))
            .executes(context -> usageError(context.getSource(), "Usage: /lct reset <target>")));

        root.then(ClientCommandManager.literal(LocalCommandNames.SUB_RESET_ALL)
            .executes(context -> executeNicknamesReset(context.getSource())));

        root.then(ClientCommandManager.literal(LocalCommandNames.SUB_LIST)
            .executes(context -> executeListAll(context.getSource())));

        root.then(ClientCommandManager.literal(LocalCommandNames.SUB_REPLACE)
            .then(ClientCommandManager.literal("list")
                .executes(context -> executeChatChangeList(context.getSource())))
            .then(ClientCommandManager.literal("clear")
                .executes(context -> executeChatChangeClear(context.getSource())))
            .then(ClientCommandManager.literal("remove")
                .then(ClientCommandManager.argument("rule", TokenArgumentType.token())
                    .executes(context -> executeChatChangeRemove(
                        context.getSource(),
                        TokenArgumentType.getToken(context, "rule")
                    )))
                .executes(context -> usageError(context.getSource(), "Usage: /lct replace remove <number|word>")))
            .then(ClientCommandManager.literal("regex")
                .then(ClientCommandManager.argument("rule", StringArgumentType.greedyString())
                    .executes(context -> executeChatChangeRegex(
                        context.getSource(),
                        StringArgumentType.getString(context, "rule")
                    )))
                .executes(context -> usageError(context.getSource(), "Usage: /lct replace regex <pattern> <replacement>")))
            .then(ClientCommandManager.argument("word", TokenArgumentType.token())
                .then(ClientCommandManager.argument("replacement", StringArgumentType.greedyString())
                    .executes(context -> executeChatChangeAdd(
                        context.getSource(),
                        TokenArgumentType.getToken(context, "word"),
                        StringArgumentType.getString(context, "replacement")
                    )))
                .executes(context -> usageError(context.getSource(), "Usage: /lct replace <word> <replacement>")))
            .executes(context -> {
                error(context.getSource(), Text.literal(
                    "Usage: /lct replace <word> <replacement> | regex <pattern> <replacement> | list | remove <number|word> | clear"));
                return 0;
            }));

        root.then(ClientCommandManager.literal(LocalCommandNames.SUB_NOTIFY)
            .then(ClientCommandManager.literal("on")
                .executes(context -> executeNotifySet(context.getSource(), true)))
            .then(ClientCommandManager.literal("off")
                .executes(context -> executeNotifySet(context.getSource(), false)))
            .executes(context -> executeNotifyToggle(context.getSource())));

        root.then(ClientCommandManager.literal(LocalCommandNames.SUB_ENTITY_COPY)
            .then(ClientCommandManager.literal("on")
                .executes(context -> executeEntityCopySet(context.getSource(), true)))
            .then(ClientCommandManager.literal("off")
                .executes(context -> executeEntityCopySet(context.getSource(), false)))
            .executes(context -> executeEntityCopyToggle(context.getSource())));

        root.executes(context -> {
            feedback(context.getSource(), Text.literal(USAGE));
            return 1;
        });

        dispatcher.register(root);
    }

    // All mod output goes through these wrappers: they suppress our own chat
    // replacement rules so feedback like "Rule added: word → x" is shown verbatim.
    private static void feedback(FabricClientCommandSource source, Text message) {
        NicknameService.withReplacementsSuppressed(() -> source.sendFeedback(message));
    }

    private static void error(FabricClientCommandSource source, Text message) {
        NicknameService.withReplacementsSuppressed(() -> source.sendError(message));
    }

    private static int usageError(FabricClientCommandSource source, String usage) {
        error(source, Text.literal(usage));
        return 0;
    }

    private static int executeLocalChat(FabricClientCommandSource source, String message) {
        if (message.isEmpty()) {
            error(source, Text.literal("Message must not be empty."));
            return 0;
        }

        if (!showLocalChatMessage(message)) {
            error(source, Text.literal("Chat is unavailable."));
            return 0;
        }

        return 1;
    }

    private static int executeNicknameChange(CommandContext<FabricClientCommandSource> context, String targetToken, String newName) {
        String normalizedTarget = CommandInputNormalizer.normalizeTarget(targetToken);
        String normalizedName = CommandInputNormalizer.normalizeQuotedValue(newName);
        if (normalizedName.isBlank()) {
            error(context.getSource(), Text.literal("New name must not be empty."));
            return 0;
        }

        EntityResolver.ResolvedTarget target = EntityResolver.resolve(context.getSource().getClient(), normalizedTarget);
        if (target == null) {
            error(context.getSource(), Text.literal("Entity/player not found: " + normalizedTarget));
            return 0;
        }

        ModState state = LocalClientTweaksClient.getState();
        Text parsedName = LegacyFormatting.parse(normalizedName);
        rememberTarget(state, target, normalizedTarget, parsedName.getString());
        if (CommandInputNormalizer.startsWithQuote(newName)) {
            state.resetOverrides(target.uuid());
            state.setNickname(target.uuid(), parsedName.copy());
            state.setHeadFullName(target.uuid(), parsedName.copy());
            state.setTabFullName(target.uuid(), parsedName.copy());
            state.save();
            feedback(context.getSource(), Text.literal("Global full name set for: ").append(target.feedbackName()));
            return 1;
        }

        state.resetOverrides(target.uuid());
        state.setNickname(target.uuid(), parsedName);
        state.save();
        feedback(context.getSource(), Text.literal("Local nickname set for: ").append(target.feedbackName()));
        return 1;
    }

    private static int executeNicknameReset(CommandContext<FabricClientCommandSource> context, String targetToken) {
        String normalizedTarget = CommandInputNormalizer.normalizeTarget(targetToken);
        EntityResolver.ResolvedTarget target = EntityResolver.resolve(context.getSource().getClient(), normalizedTarget);
        if (target == null) {
            error(context.getSource(), Text.literal("Entity/player not found: " + normalizedTarget));
            return 0;
        }

        ModState state = LocalClientTweaksClient.getState();
        boolean removed = state.resetOverrides(target.uuid());
        state.save();
        if (removed) {
            feedback(context.getSource(), Text.literal("Local overrides reset for: ").append(target.feedbackName()));
            return 1;
        }

        error(context.getSource(), Text.literal("Target has no local overrides."));
        return 0;
    }

    private static int executeChatChangeAdd(FabricClientCommandSource source, String word, String rawReplacement) {
        if (word.isBlank()) {
            error(source, Text.literal("Word must not be empty."));
            return 0;
        }

        String replacement = CommandInputNormalizer.normalizeQuotedValue(rawReplacement);
        if (replacement.isBlank()) {
            error(source, Text.literal("Replacement must not be empty."));
            return 0;
        }

        ModState state = LocalClientTweaksClient.getState();
        state.addChatRule(ChatRule.literal(word, replacement));
        state.save();
        feedback(source, Text.literal("Rule added: " + word + " → ").append(LegacyFormatting.parse(replacement)));
        return 1;
    }

    private static int executeChatChangeRegex(FabricClientCommandSource source, String rawRule) {
        String[] parts = CommandInputNormalizer.splitFirstToken(rawRule);
        String pattern = parts[0];
        String replacement = CommandInputNormalizer.normalizeQuotedValue(parts[1]);

        if (pattern.isBlank() || replacement.isBlank()) {
            error(source, Text.literal("Usage: /lct replace regex <pattern> <replacement> (use \\s for a space in the pattern)"));
            return 0;
        }

        ModState state = LocalClientTweaksClient.getState();
        try {
            state.addChatRule(ChatRule.regex(pattern, replacement));
        } catch (PatternSyntaxException e) {
            error(source, Text.literal("Invalid regular expression: " + e.getDescription()));
            return 0;
        }

        state.save();
        feedback(source, Text.literal("Regex rule added: " + pattern + " → ").append(LegacyFormatting.parse(replacement)));
        return 1;
    }

    private static int executeChatChangeList(FabricClientCommandSource source) {
        ModState state = LocalClientTweaksClient.getState();
        if (state.getChatRules().isEmpty()) {
            feedback(source, Text.literal("No replacement rules."));
            return 1;
        }

        sendRuleList(source, state);
        return 1;
    }

    private static void sendRuleList(FabricClientCommandSource source, ModState state) {
        feedback(source, Text.literal("Replacement rules (" + state.getChatRules().size() + "):"));
        int index = 1;
        for (ChatRule rule : state.getChatRules()) {
            String kind = rule.isRegex() ? "[regex] " : "";
            feedback(source, Text.literal("  " + index + ". " + kind + rule.pattern() + " → ")
                .append(LegacyFormatting.parse(rule.replacementLegacy())));
            index++;
        }
    }

    /** Accepts either a 1-based rule number from the list or the rule's pattern itself. */
    private static int executeChatChangeRemove(FabricClientCommandSource source, String token) {
        ModState state = LocalClientTweaksClient.getState();
        ChatRule removed;
        try {
            removed = state.removeChatRule(Integer.parseInt(token));
        } catch (NumberFormatException ignored) {
            removed = state.removeChatRuleByPattern(token);
        }

        if (removed == null) {
            error(source, Text.literal("No rule \"" + token + "\". See /lct replace list"));
            return 0;
        }

        state.save();
        feedback(source, Text.literal("Rule removed: " + removed.pattern()));
        return 1;
    }

    private static int executeChatChangeClear(FabricClientCommandSource source) {
        ModState state = LocalClientTweaksClient.getState();
        int removed = state.clearChatRules();
        state.save();
        feedback(source, Text.literal("Replacement rules cleared: " + removed));
        return 1;
    }

    private static int executeTabNicknameChange(CommandContext<FabricClientCommandSource> context, String targetToken, String newFullName) {
        String normalizedTarget = CommandInputNormalizer.normalizeTarget(targetToken);
        String normalizedFullName = CommandInputNormalizer.normalizeQuotedValue(newFullName);
        if (normalizedFullName.isBlank()) {
            error(context.getSource(), Text.literal("New name must not be empty."));
            return 0;
        }

        EntityResolver.ResolvedTarget target = EntityResolver.resolve(context.getSource().getClient(), normalizedTarget);
        if (target == null) {
            error(context.getSource(), Text.literal("Entity/player not found: " + normalizedTarget));
            return 0;
        }

        ModState state = LocalClientTweaksClient.getState();
        Text parsedFullName = LegacyFormatting.parse(normalizedFullName);
        rememberTarget(state, target, normalizedTarget, parsedFullName.getString());
        state.setTabFullName(target.uuid(), parsedFullName);
        state.save();
        feedback(context.getSource(), Text.literal("TAB name set for: ").append(target.feedbackName()));
        return 1;
    }

    private static int executeHeadNicknameChange(CommandContext<FabricClientCommandSource> context, String targetToken, String newFullName) {
        String normalizedTarget = CommandInputNormalizer.normalizeTarget(targetToken);
        String normalizedFullName = CommandInputNormalizer.normalizeQuotedValue(newFullName);
        if (normalizedFullName.isBlank()) {
            error(context.getSource(), Text.literal("New name must not be empty."));
            return 0;
        }

        EntityResolver.ResolvedTarget target = EntityResolver.resolve(context.getSource().getClient(), normalizedTarget);
        if (target == null) {
            error(context.getSource(), Text.literal("Entity/player not found: " + normalizedTarget));
            return 0;
        }

        ModState state = LocalClientTweaksClient.getState();
        Text parsedFullName = LegacyFormatting.parse(normalizedFullName);
        rememberTarget(state, target, normalizedTarget, parsedFullName.getString());
        state.setHeadFullName(target.uuid(), parsedFullName);
        state.save();
        feedback(context.getSource(), Text.literal("HEAD name set for: ").append(target.feedbackName()));
        return 1;
    }

    private static int executeListAll(FabricClientCommandSource source) {
        ModState state = LocalClientTweaksClient.getState();
        Map<UUID, Text> nicknames = state.nicknamesView();
        Map<UUID, Text> headNames = state.headFullNamesView();
        Map<UUID, Text> tabNames = state.tabFullNamesView();
        boolean noNames = nicknames.isEmpty() && headNames.isEmpty() && tabNames.isEmpty();

        refreshKnownNames(source.getClient(), state);

        if (noNames && state.getChatRules().isEmpty()) {
            feedback(source, Text.literal("No local overrides or replacement rules."));
            return 1;
        }

        sendNameSection(source, "Nicknames", nicknames);
        sendNameSection(source, "HEAD names", headNames);
        sendNameSection(source, "TAB names", tabNames);
        if (!state.getChatRules().isEmpty()) {
            sendRuleList(source, state);
        }
        return 1;
    }

    private static void sendNameSection(FabricClientCommandSource source, String title, Map<UUID, Text> entries) {
        if (entries.isEmpty()) {
            return;
        }

        feedback(source, Text.literal(title + " (" + entries.size() + "):"));
        for (Map.Entry<UUID, Text> entry : entries.entrySet()) {
            feedback(source, Text.literal("  " + describeTarget(source.getClient(), entry.getKey()) + " → ")
                .append(entry.getValue().copy()));
        }
    }

    /** "realName [nickname]" when a nickname is set and differs, else just the real name. */
    private static String labelWithNickname(UUID uuid, String realName) {
        Text nickname = LocalClientTweaksClient.getState().getNickname(uuid);
        if (nickname == null) {
            return realName;
        }

        String nickPlain = nickname.getString();
        if (nickPlain.isBlank() || nickPlain.equals(realName)) {
            return realName;
        }

        return realName + " [" + nickPlain + "]";
    }

    private static String describeTarget(MinecraftClient client, UUID uuid) {
        // Stored name first: it was captured at rename time from the real
        // profile, while a live lookup may already show replaced names.
        String known = LocalClientTweaksClient.getState().getKnownName(uuid);
        if (known != null) {
            return labelWithNickname(uuid, known);
        }

        String live = resolveLiveName(client, uuid);
        if (live != null) {
            return labelWithNickname(uuid, live);
        }

        return uuid.toString().substring(0, 8) + "…";
    }

    private static String resolveLiveName(MinecraftClient client, UUID uuid) {
        if (client != null && client.getNetworkHandler() != null) {
            PlayerListEntry entry = client.getNetworkHandler().getPlayerListEntry(uuid);
            if (entry != null) {
                return entry.getProfile().getName();
            }
        }

        if (client != null && client.world != null) {
            Entity entity = client.world.getEntity(uuid);
            if (entity != null) {
                return entity.getName().getString();
            }
        }

        return null;
    }

    /**
     * Fills in missing real names for online targets and repairs entries
     * poisoned by earlier versions (where an already-overridden display name
     * could be stored as the "real" one).
     */
    private static void refreshKnownNames(MinecraftClient client, ModState state) {
        boolean changed = false;
        Set<UUID> targets = new LinkedHashSet<>();
        targets.addAll(state.nicknamesView().keySet());
        targets.addAll(state.headFullNamesView().keySet());
        targets.addAll(state.tabFullNamesView().keySet());

        for (UUID uuid : targets) {
            String known = state.getKnownName(uuid);
            boolean poisoned = known != null && matchesOverride(state, uuid, known, null);
            if (known != null && !poisoned) {
                continue;
            }

            if (rememberRealName(state, uuid, resolveLiveName(client, uuid), null)) {
                changed = true;
            } else if (poisoned) {
                // Better an honest UUID than one of our own fake names.
                state.forgetName(uuid);
                changed = true;
            }
        }

        if (changed) {
            state.save();
        }
    }

    /**
     * Stores the target's real name. Prefers the resolver's plain name, then
     * the token the user targeted by; both are rejected when they merely echo
     * one of our overrides (the display may already be replaced).
     */
    private static void rememberTarget(ModState state, EntityResolver.ResolvedTarget target, String targetToken, String newOverridePlain) {
        if (rememberRealName(state, target.uuid(), target.plainName(), newOverridePlain)) {
            return;
        }
        if (isNameToken(targetToken)) {
            rememberRealName(state, target.uuid(), targetToken, newOverridePlain);
        }
    }

    private static boolean rememberRealName(ModState state, UUID uuid, String candidate, String newOverridePlain) {
        if (candidate == null || candidate.isBlank()) {
            return false;
        }
        if (matchesOverride(state, uuid, candidate, newOverridePlain)) {
            return false;
        }
        return state.rememberName(uuid, candidate);
    }

    private static boolean matchesOverride(ModState state, UUID uuid, String candidate, String newOverridePlain) {
        return textEquals(state.getNickname(uuid), candidate)
            || textEquals(state.getHeadFullName(uuid), candidate)
            || textEquals(state.getTabFullName(uuid), candidate)
            || candidate.equals(newOverridePlain);
    }

    private static boolean textEquals(Text text, String value) {
        return text != null && text.getString().equals(value);
    }

    /** True for plain name tokens: not @crosshair, not a UUID, not an entity id. */
    private static boolean isNameToken(String token) {
        if (token == null || token.isBlank() || token.startsWith("@")) {
            return false;
        }
        try {
            UUID.fromString(token);
            return false;
        } catch (IllegalArgumentException ignored) {
        }
        try {
            Integer.parseInt(token);
            return false;
        } catch (NumberFormatException ignored) {
        }
        return true;
    }

    private static int executeNicknamesReset(FabricClientCommandSource source) {
        ModState state = LocalClientTweaksClient.getState();
        int removed = state.resetAllOverrides();
        int rulesCleared = state.clearChatRules();
        state.save();
        feedback(source, Text.literal("All local overrides reset: " + removed
            + ", replacement rules cleared: " + rulesCleared + "."));
        return 1;
    }

    private static int executeNotifyToggle(FabricClientCommandSource source) {
        ModState state = LocalClientTweaksClient.getState();
        return executeNotifySet(source, !state.isShowAllMessages());
    }

    private static int executeEntityCopyToggle(FabricClientCommandSource source) {
        ModState state = LocalClientTweaksClient.getState();
        return executeEntityCopySet(source, !state.isCopyEntityNameOnShiftClick());
    }

    private static int executeEntityCopySet(FabricClientCommandSource source, boolean enabled) {
        ModState state = LocalClientTweaksClient.getState();
        state.setCopyEntityNameOnShiftClick(enabled);
        state.save();
        feedback(source, Text.literal(enabled
            ? "Shift+RMB entity name copying enabled."
            : "Shift+RMB entity name copying disabled."));
        return 1;
    }

    private static int executeNotifySet(FabricClientCommandSource source, boolean enabled) {
        ModState state = LocalClientTweaksClient.getState();
        state.setShowAllMessages(enabled);
        state.save();
        feedback(source, Text.literal(enabled ? "Mod notifications enabled." : "Mod notifications hidden."));
        return 1;
    }

    private static CompletableFuture<Suggestions> suggestTargets(CommandContext<FabricClientCommandSource> context, SuggestionsBuilder builder) {
        String remaining = builder.getRemainingLowerCase();
        for (String suggestion : NicknameService.collectTargetSuggestions(context.getSource().getClient())) {
            if (suggestion.toLowerCase(Locale.ROOT).startsWith(remaining)) {
                builder.suggest(suggestion);
            }
        }
        return builder.buildFuture();
    }

    private static void copyEntityName(Entity entity, boolean plain) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) {
            return;
        }

        String serialized = plain
            ? entity.getDisplayName().getString()
            : LegacyFormatting.toLegacy(entity.getDisplayName());
        client.keyboard.setClipboard(serialized);
        LocalClientTweaksClient.notify(Text.literal(plain
            ? "Entity name copied (plain): "
            : "Entity name copied: ").append(entity.getDisplayName()));
    }
}
