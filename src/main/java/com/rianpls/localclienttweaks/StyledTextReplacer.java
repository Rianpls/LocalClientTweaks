package com.rianpls.localclienttweaks;

import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;

public final class StyledTextReplacer {
    private StyledTextReplacer() {
    }

    public static Text replaceAll(Text source, List<ReplacementRule> rules) {
        if (source == null || rules == null || rules.isEmpty()) {
            return source;
        }

        List<StyledCharacter> flattened = flatten(source);
        if (flattened.isEmpty()) {
            return source;
        }

        StringBuilder plain = new StringBuilder(flattened.size());
        for (StyledCharacter item : flattened) {
            plain.append(item.character);
        }

        MutableText out = Text.empty();
        int cursor = 0;
        boolean replacedAny = false;

        while (cursor < plain.length()) {
            Match match = findNextMatch(plain, cursor, rules);
            if (match == null) {
                appendStyledRange(out, flattened, cursor, plain.length());
                break;
            }

            if (match.start > cursor) {
                appendStyledRange(out, flattened, cursor, match.start);
            }

            out.append(match.replacement);
            // Continue after the match: replaced output is never rescanned.
            cursor = match.end;
            replacedAny = true;
        }

        return replacedAny ? out : source;
    }

    private static Match findNextMatch(StringBuilder plain, int fromIndex, List<ReplacementRule> rules) {
        Match best = null;

        for (ReplacementRule rule : rules) {
            Match candidate = switch (rule) {
                case ReplacementRule.Literal literal -> findLiteral(plain, fromIndex, literal);
                case ReplacementRule.Regex regex -> findRegex(plain, fromIndex, regex);
            };

            if (candidate == null) {
                continue;
            }

            if (best == null || candidate.start < best.start
                || (candidate.start == best.start && candidate.end > best.end)) {
                best = candidate;
            }
        }

        return best;
    }

    private static Match findLiteral(StringBuilder plain, int fromIndex, ReplacementRule.Literal rule) {
        String needle = rule.needle();
        if (needle == null || needle.isEmpty()) {
            return null;
        }

        int searchFrom = fromIndex;
        while (searchFrom <= plain.length() - needle.length()) {
            int index = plain.indexOf(needle, searchFrom);
            if (index < 0) {
                return null;
            }

            int end = index + needle.length();
            if (!rule.wholeWord() || isWordBoundary(plain, index, end)) {
                return new Match(index, end, rule.replacement().copy());
            }

            searchFrom = index + 1;
        }

        return null;
    }

    private static Match findRegex(StringBuilder plain, int fromIndex, ReplacementRule.Regex rule) {
        Matcher matcher = rule.pattern().matcher(plain);
        int searchFrom = fromIndex;

        while (searchFrom <= plain.length() && matcher.find(searchFrom)) {
            if (matcher.end() > matcher.start()) {
                String expanded = expandGroups(rule.replacementTemplate(), matcher);
                return new Match(matcher.start(), matcher.end(), LegacyFormatting.parse(expanded));
            }

            // Zero-length match: step forward to avoid an infinite loop.
            searchFrom = matcher.start() + 1;
        }

        return null;
    }

    private static String expandGroups(String template, Matcher matcher) {
        if (template == null || template.indexOf('$') < 0) {
            return template == null ? "" : template;
        }

        StringBuilder out = new StringBuilder(template.length());
        int i = 0;
        while (i < template.length()) {
            char ch = template.charAt(i);
            if (ch == '$' && i + 1 < template.length()) {
                char next = template.charAt(i + 1);
                if (next == '$') {
                    out.append('$');
                    i += 2;
                    continue;
                }
                if (next >= '0' && next <= '9') {
                    int group = next - '0';
                    if (group <= matcher.groupCount()) {
                        String value = matcher.group(group);
                        if (value != null) {
                            out.append(value);
                        }
                        i += 2;
                        continue;
                    }
                }
            }
            out.append(ch);
            i++;
        }
        return out.toString();
    }

    private static boolean isWordBoundary(StringBuilder plain, int start, int end) {
        if (start > 0 && isWordChar(plain.charAt(start - 1))) {
            return false;
        }
        return end >= plain.length() || !isWordChar(plain.charAt(end));
    }

    private static boolean isWordChar(char ch) {
        return Character.isLetterOrDigit(ch) || ch == '_';
    }

    private static List<StyledCharacter> flatten(Text source) {
        List<StyledCharacter> out = new ArrayList<>();
        source.visit((style, value) -> {
            for (int i = 0; i < value.length(); i++) {
                out.add(new StyledCharacter(value.charAt(i), style));
            }
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }

    private static void appendStyledRange(MutableText out, List<StyledCharacter> flattened, int startInclusive, int endExclusive) {
        if (startInclusive >= endExclusive) {
            return;
        }

        Style currentStyle = flattened.get(startInclusive).style;
        StringBuilder segment = new StringBuilder();

        for (int i = startInclusive; i < endExclusive; i++) {
            StyledCharacter current = flattened.get(i);
            if (!Objects.equals(currentStyle, current.style)) {
                out.append(Text.literal(segment.toString()).setStyle(currentStyle));
                segment.setLength(0);
                currentStyle = current.style;
            }
            segment.append(current.character);
        }

        if (!segment.isEmpty()) {
            out.append(Text.literal(segment.toString()).setStyle(currentStyle));
        }
    }

    private record StyledCharacter(char character, Style style) {
    }

    private record Match(int start, int end, Text replacement) {
    }
}
