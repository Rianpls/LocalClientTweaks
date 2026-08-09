package com.rianpls.localclienttweaks;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.text.Text;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.PatternSyntaxException;

public final class ModState {
    private static final Gson GSON = new GsonBuilder()
        .setPrettyPrinting()
        .disableHtmlEscaping()
        .create();

    private static final String FILE_NAME = "localclienttweaks.json";
    // Pre-rename config (mod used to be called LocalChatTools); read once as
    // a fallback, then the next save writes the new file.
    private static final String LEGACY_FILE_NAME = "localchattools.json";

    private final Path file;
    private boolean showAllMessages;
    private boolean copyEntityNameOnShiftClick;
    private final Map<UUID, Text> nicknames = new LinkedHashMap<>();
    private final Map<UUID, Text> headFullNames = new LinkedHashMap<>();
    private final Map<UUID, Text> tabFullNames = new LinkedHashMap<>();
    // Last known plain name per overridden target, so /lct list stays
    // readable when the player is offline.
    private final Map<UUID, String> knownNames = new LinkedHashMap<>();
    private final List<ChatRule> chatRules = new ArrayList<>();

    private ModState(Path file) {
        this.file = file;
        this.showAllMessages = true;
        this.copyEntityNameOnShiftClick = true;
    }

    public static ModState load() {
        Path configDir = FabricLoader.getInstance().getConfigDir();
        ModState state = new ModState(configDir.resolve(FILE_NAME));
        Path source = Files.exists(state.file) ? state.file : configDir.resolve(LEGACY_FILE_NAME);
        state.readFile(source);
        return state;
    }

    public boolean isShowAllMessages() {
        return showAllMessages;
    }

    public void setShowAllMessages(boolean showAllMessages) {
        this.showAllMessages = showAllMessages;
    }

    public boolean isCopyEntityNameOnShiftClick() {
        return copyEntityNameOnShiftClick;
    }

    public void setCopyEntityNameOnShiftClick(boolean value) {
        this.copyEntityNameOnShiftClick = value;
    }

    /** Remembers the target's plain name; returns true when it changed. */
    public boolean rememberName(UUID uuid, String plainName) {
        if (plainName == null || plainName.isBlank() || plainName.equals(uuid.toString())) {
            return false;
        }
        return !plainName.equals(knownNames.put(uuid, plainName));
    }

    public void forgetName(UUID uuid) {
        knownNames.remove(uuid);
    }

    public String getKnownName(UUID uuid) {
        return knownNames.get(uuid);
    }

    public Text getNickname(UUID uuid) {
        return nicknames.get(uuid);
    }

    public void setNickname(UUID uuid, Text value) {
        nicknames.put(uuid, value);
    }

    public Text getHeadFullName(UUID uuid) {
        return headFullNames.get(uuid);
    }

    public void setHeadFullName(UUID uuid, Text value) {
        headFullNames.put(uuid, value);
    }

    public Text getTabFullName(UUID uuid) {
        return tabFullNames.get(uuid);
    }

    public void setTabFullName(UUID uuid, Text value) {
        tabFullNames.put(uuid, value);
    }

    public Map<UUID, Text> nicknamesView() {
        return Collections.unmodifiableMap(nicknames);
    }

    public Map<UUID, Text> headFullNamesView() {
        return Collections.unmodifiableMap(headFullNames);
    }

    public Map<UUID, Text> tabFullNamesView() {
        return Collections.unmodifiableMap(tabFullNames);
    }

    public List<ChatRule> getChatRules() {
        return Collections.unmodifiableList(chatRules);
    }

    /** Adds a rule; a rule with the same pattern and kind is replaced in place. */
    public void addChatRule(ChatRule rule) {
        for (int i = 0; i < chatRules.size(); i++) {
            if (chatRules.get(i).sameKey(rule)) {
                chatRules.set(i, rule);
                return;
            }
        }
        chatRules.add(rule);
    }

    /** Removes the rule with the given 1-based index; returns it, or null when out of range. */
    public ChatRule removeChatRule(int oneBasedIndex) {
        int index = oneBasedIndex - 1;
        if (index < 0 || index >= chatRules.size()) {
            return null;
        }
        return chatRules.remove(index);
    }

    /** Removes the first rule whose pattern equals the given text; returns it, or null. */
    public ChatRule removeChatRuleByPattern(String pattern) {
        for (int i = 0; i < chatRules.size(); i++) {
            if (chatRules.get(i).pattern().equals(pattern)) {
                return chatRules.remove(i);
            }
        }
        return null;
    }

    public int clearChatRules() {
        int count = chatRules.size();
        chatRules.clear();
        return count;
    }

    // Known names are a cache, not an override: they survive resetOverrides so
    // that re-applying a nickname keeps the real name. Orphans are dropped on save().
    public boolean resetOverrides(UUID uuid) {
        boolean changed = false;
        changed |= nicknames.remove(uuid) != null;
        changed |= headFullNames.remove(uuid) != null;
        changed |= tabFullNames.remove(uuid) != null;
        return changed;
    }

    public int resetAllOverrides() {
        Set<UUID> affected = new HashSet<>();
        affected.addAll(nicknames.keySet());
        affected.addAll(headFullNames.keySet());
        affected.addAll(tabFullNames.keySet());

        nicknames.clear();
        headFullNames.clear();
        tabFullNames.clear();
        knownNames.clear();
        return affected.size();
    }

    public void save() {
        StoredState stored = new StoredState();
        stored.showAllMessages = showAllMessages;
        stored.copyEntityNameOnShiftClick = copyEntityNameOnShiftClick;
        for (Map.Entry<UUID, String> entry : knownNames.entrySet()) {
            UUID id = entry.getKey();
            boolean hasOverride = nicknames.containsKey(id) || headFullNames.containsKey(id) || tabFullNames.containsKey(id);
            if (hasOverride) {
                stored.knownNames.put(id.toString(), entry.getValue());
            }
        }
        for (Map.Entry<UUID, Text> entry : nicknames.entrySet()) {
            stored.nicknames.put(entry.getKey().toString(), LegacyFormatting.toLegacy(entry.getValue()));
        }
        for (Map.Entry<UUID, Text> entry : headFullNames.entrySet()) {
            stored.headFullNames.put(entry.getKey().toString(), LegacyFormatting.toLegacy(entry.getValue()));
        }
        for (Map.Entry<UUID, Text> entry : tabFullNames.entrySet()) {
            stored.tabFullNames.put(entry.getKey().toString(), LegacyFormatting.toLegacy(entry.getValue()));
        }
        for (ChatRule rule : chatRules) {
            StoredRule storedRule = new StoredRule();
            storedRule.pattern = rule.pattern();
            storedRule.regex = rule.isRegex();
            storedRule.replacement = rule.replacementLegacy();
            stored.chatRules.add(storedRule);
        }

        try {
            Files.createDirectories(file.getParent());
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            try (Writer writer = Files.newBufferedWriter(temp)) {
                GSON.toJson(stored, writer);
            }
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LocalClientTweaksClient.LOGGER.error("Failed to save config {}", file, e);
        }
    }

    private void readFile(Path source) {
        if (!Files.exists(source)) {
            return;
        }

        try (Reader reader = Files.newBufferedReader(source)) {
            StoredState stored = GSON.fromJson(reader, StoredState.class);
            if (stored == null) {
                return;
            }

            showAllMessages = stored.showAllMessages;
            copyEntityNameOnShiftClick = stored.copyEntityNameOnShiftClick;
            nicknames.clear();
            headFullNames.clear();
            tabFullNames.clear();
            knownNames.clear();
            chatRules.clear();
            readMap(stored.nicknames, nicknames);
            readMap(stored.headFullNames, headFullNames);
            readMap(stored.tabFullNames, tabFullNames);
            readKnownNames(stored.knownNames);
            readRules(stored.chatRules);
        } catch (IOException | JsonParseException e) {
            LocalClientTweaksClient.LOGGER.error("Failed to read config {}, keeping defaults", source, e);
        }
    }

    private void readMap(Map<String, String> input, Map<UUID, Text> output) {
        if (input == null) {
            return;
        }
        for (Map.Entry<String, String> entry : input.entrySet()) {
            try {
                UUID uuid = UUID.fromString(entry.getKey());
                output.put(uuid, LegacyFormatting.parse(entry.getValue()));
            } catch (IllegalArgumentException ignored) {
                LocalClientTweaksClient.LOGGER.warn("Invalid UUID in localclienttweaks config: {}", entry.getKey());
            }
        }
    }

    private void readKnownNames(Map<String, String> input) {
        if (input == null) {
            return;
        }
        for (Map.Entry<String, String> entry : input.entrySet()) {
            try {
                knownNames.put(UUID.fromString(entry.getKey()), entry.getValue());
            } catch (IllegalArgumentException ignored) {
                LocalClientTweaksClient.LOGGER.warn("Invalid UUID in localclienttweaks config: {}", entry.getKey());
            }
        }
    }

    private void readRules(List<StoredRule> input) {
        if (input == null) {
            return;
        }
        for (StoredRule storedRule : input) {
            if (storedRule == null || storedRule.pattern == null || storedRule.pattern.isEmpty()
                || storedRule.replacement == null) {
                continue;
            }
            try {
                chatRules.add(ChatRule.of(storedRule.pattern, storedRule.regex, storedRule.replacement));
            } catch (PatternSyntaxException e) {
                LocalClientTweaksClient.LOGGER.warn("Skipping invalid chat rule regex: {}", storedRule.pattern, e);
            }
        }
    }

    private static final class StoredState {
        boolean showAllMessages = true;
        boolean copyEntityNameOnShiftClick = true;
        Map<String, String> nicknames = new LinkedHashMap<>();
        Map<String, String> headFullNames = new LinkedHashMap<>();
        Map<String, String> tabFullNames = new LinkedHashMap<>();
        Map<String, String> knownNames = new LinkedHashMap<>();
        List<StoredRule> chatRules = new ArrayList<>();
    }

    private static final class StoredRule {
        String pattern;
        boolean regex;
        String replacement;
    }
}
