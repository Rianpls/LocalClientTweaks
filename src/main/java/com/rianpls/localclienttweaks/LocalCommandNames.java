package com.rianpls.localclienttweaks;

import java.util.Set;

public final class LocalCommandNames {
    /** Single command root; avoids clashing with server-side commands. */
    public static final String ROOT = "lct";

    public static final String SUB_CHAT = "chat";
    public static final String SUB_NICK = "nick";
    public static final String SUB_HEAD_NICK = "headnick";
    public static final String SUB_TAB_NICK = "tabnick";
    public static final String SUB_RESET = "reset";
    public static final String SUB_RESET_ALL = "resetall";
    public static final String SUB_LIST = "list";
    public static final String SUB_REPLACE = "replace";
    public static final String SUB_NOTIFY = "notify";
    public static final String SUB_ENTITY_COPY = "entitycopy";

    // Used to bypass vanilla chat normalization (trim + whitespace collapsing
    // + length cap) so raw arguments like regex patterns survive intact.
    private static final Set<String> ROOT_COMMANDS = Set.of(ROOT);

    private LocalCommandNames() {
    }

    public static boolean isLocalCommandInput(String input) {
        String root = extractRootCommand(input);
        return root != null && ROOT_COMMANDS.contains(root);
    }

    public static String extractRootCommand(String input) {
        if (input == null) {
            return null;
        }

        String trimmed = input.trim();
        if (trimmed.isEmpty()) {
            return null;
        }

        int start = trimmed.charAt(0) == '/' ? 1 : 0;
        if (start >= trimmed.length()) {
            return null;
        }

        int end = start;
        while (end < trimmed.length() && !Character.isWhitespace(trimmed.charAt(end))) {
            end++;
        }

        if (end <= start) {
            return null;
        }

        return trimmed.substring(start, end);
    }
}
