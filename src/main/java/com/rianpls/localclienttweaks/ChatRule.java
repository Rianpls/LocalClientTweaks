package com.rianpls.localclienttweaks;

import java.util.Objects;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * A user-defined chat replacement rule, as stored in the config. The
 * replacement keeps its legacy form so it can round-trip through JSON.
 */
public final class ChatRule {
    private final String pattern;
    private final boolean regex;
    private final String replacementLegacy;
    private final ReplacementRule compiled;

    private ChatRule(String pattern, boolean regex, String replacementLegacy, ReplacementRule compiled) {
        this.pattern = pattern;
        this.regex = regex;
        this.replacementLegacy = replacementLegacy;
        this.compiled = compiled;
    }

    public static ChatRule literal(String word, String replacementLegacy) {
        Objects.requireNonNull(word);
        Objects.requireNonNull(replacementLegacy);
        ReplacementRule compiled = new ReplacementRule.Literal(word, LegacyFormatting.parse(replacementLegacy), true);
        return new ChatRule(word, false, replacementLegacy, compiled);
    }

    public static ChatRule regex(String pattern, String replacementLegacy) throws PatternSyntaxException {
        Objects.requireNonNull(pattern);
        Objects.requireNonNull(replacementLegacy);
        ReplacementRule compiled = new ReplacementRule.Regex(Pattern.compile(pattern), replacementLegacy);
        return new ChatRule(pattern, true, replacementLegacy, compiled);
    }

    public static ChatRule of(String pattern, boolean regex, String replacementLegacy) throws PatternSyntaxException {
        return regex ? regex(pattern, replacementLegacy) : literal(pattern, replacementLegacy);
    }

    public String pattern() {
        return pattern;
    }

    public boolean isRegex() {
        return regex;
    }

    public String replacementLegacy() {
        return replacementLegacy;
    }

    public ReplacementRule toReplacementRule() {
        return compiled;
    }

    /** Rules are keyed by pattern + kind; adding a rule with the same key replaces the old one. */
    public boolean sameKey(ChatRule other) {
        return other != null && regex == other.regex && pattern.equals(other.pattern);
    }
}
