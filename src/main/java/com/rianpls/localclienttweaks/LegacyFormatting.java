package com.rianpls.localclienttweaks;

import net.minecraft.text.MutableText;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;
import net.minecraft.util.Formatting;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public final class LegacyFormatting {
    private static final Map<Character, Formatting> LEGACY_CODES = new HashMap<>();
    private static final Map<Integer, Character> LEGACY_COLOR_BY_RGB = new HashMap<>();

    static {
        for (Formatting formatting : Formatting.values()) {
            char code = Character.toLowerCase(formatting.getCode());
            LEGACY_CODES.put(code, formatting);
            Integer rgb = formatting.getColorValue();
            if (formatting.isColor() && rgb != null) {
                LEGACY_COLOR_BY_RGB.put(rgb, code);
            }
        }
    }

    private LegacyFormatting() {
    }

    public static MutableText parse(String input) {
        if (input == null || input.isEmpty()) {
            return Text.empty();
        }

        MutableText root = Text.empty();
        Style currentStyle = Style.EMPTY;
        StringBuilder currentSegment = new StringBuilder();

        int i = 0;
        while (i < input.length()) {
            char ch = input.charAt(i);
            if (ch != '&') {
                currentSegment.append(ch);
                i++;
                continue;
            }

            if (i + 1 >= input.length()) {
                currentSegment.append(ch);
                i++;
                continue;
            }

            char marker = input.charAt(i + 1);

            if (marker == '#') {
                int hexEnd = i + 8;
                if (hexEnd <= input.length()) {
                    String hex = input.substring(i + 2, hexEnd);
                    if (isHex(hex)) {
                        flush(root, currentSegment, currentStyle);
                        currentStyle = Style.EMPTY.withColor(TextColor.fromRgb(Integer.parseInt(hex, 16)));
                        i = hexEnd;
                        continue;
                    }
                }
            }

            if (marker == 'x' || marker == 'X') {
                String hex = parseSectionHex(input, i);
                if (hex != null) {
                    flush(root, currentSegment, currentStyle);
                    currentStyle = Style.EMPTY.withColor(TextColor.fromRgb(Integer.parseInt(hex, 16)));
                    i += 14;
                    continue;
                }
            }

            Formatting formatting = LEGACY_CODES.get(Character.toLowerCase(marker));
            if (formatting != null) {
                flush(root, currentSegment, currentStyle);
                currentStyle = applyFormattingCode(currentStyle, formatting);
                i += 2;
                continue;
            }

            currentSegment.append(ch);
            i++;
        }

        flush(root, currentSegment, currentStyle);
        return root;
    }

    public static String toLegacy(Text text) {
        if (text == null) {
            return "";
        }
        return toLegacy(text.asOrderedText());
    }

    /** Plain visible text with no formatting codes. */
    public static String toPlain(OrderedText orderedText) {
        if (orderedText == null) {
            return "";
        }

        StringBuilder out = new StringBuilder();
        orderedText.accept((index, style, codePoint) -> {
            out.appendCodePoint(codePoint);
            return true;
        });
        return out.toString();
    }

    public static String toLegacy(OrderedText orderedText) {
        if (orderedText == null) {
            return "";
        }

        StringBuilder out = new StringBuilder();
        Style[] previous = new Style[] { null };

        orderedText.accept((index, style, codePoint) -> {
            if (!Objects.equals(previous[0], style)) {
                appendStyleTransition(out, previous[0], style);
                previous[0] = style;
            }
            out.appendCodePoint(codePoint);
            return true;
        });

        return out.toString();
    }

    private static void appendStyleTransition(StringBuilder out, Style oldStyle, Style newStyle) {
        if (newStyle == null || isLegacyEmpty(newStyle)) {
            if (oldStyle != null && !isLegacyEmpty(oldStyle)) {
                out.append("&r");
            }
            return;
        }

        if (oldStyle != null && !isLegacyEmpty(oldStyle)) {
            out.append("&r");
        }

        TextColor color = newStyle.getColor();
        if (color != null) {
            Integer rgb = color.getRgb();
            Character legacy = LEGACY_COLOR_BY_RGB.get(rgb);
            if (legacy != null) {
                out.append('&').append(legacy);
            } else {
                out.append("&#").append(String.format(Locale.ROOT, "%06X", rgb));
            }
        }

        if (newStyle.isObfuscated()) {
            out.append("&k");
        }
        if (newStyle.isBold()) {
            out.append("&l");
        }
        if (newStyle.isStrikethrough()) {
            out.append("&m");
        }
        if (newStyle.isUnderlined()) {
            out.append("&n");
        }
        if (newStyle.isItalic()) {
            out.append("&o");
        }
    }

    private static Style applyFormattingCode(Style currentStyle, Formatting formatting) {
        if (formatting == Formatting.RESET) {
            return Style.EMPTY;
        }

        if (formatting.isColor()) {
            return Style.EMPTY.withColor(formatting);
        }

        return switch (formatting) {
            case BOLD -> currentStyle.withBold(true);
            case ITALIC -> currentStyle.withItalic(true);
            case UNDERLINE -> currentStyle.withUnderline(true);
            case STRIKETHROUGH -> currentStyle.withStrikethrough(true);
            case OBFUSCATED -> currentStyle.withObfuscated(true);
            default -> currentStyle;
        };
    }

    private static boolean isLegacyEmpty(Style style) {
        return style.getColor() == null
            && !style.isBold()
            && !style.isItalic()
            && !style.isUnderlined()
            && !style.isStrikethrough()
            && !style.isObfuscated();
    }

    private static String parseSectionHex(String input, int offset) {
        if (offset + 14 > input.length()) {
            return null;
        }

        StringBuilder hex = new StringBuilder(6);
        int cursor = offset + 2;
        for (int i = 0; i < 6; i++) {
            if (input.charAt(cursor) != '&') {
                return null;
            }
            char digit = input.charAt(cursor + 1);
            if (!isHexDigit(digit)) {
                return null;
            }
            hex.append(digit);
            cursor += 2;
        }
        return hex.toString();
    }

    private static boolean isHex(String value) {
        if (value.length() != 6) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            if (!isHexDigit(value.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isHexDigit(char ch) {
        return (ch >= '0' && ch <= '9')
            || (ch >= 'a' && ch <= 'f')
            || (ch >= 'A' && ch <= 'F');
    }

    private static void flush(MutableText root, StringBuilder segment, Style style) {
        if (segment.length() == 0) {
            return;
        }
        root.append(Text.literal(segment.toString()).setStyle(style));
        segment.setLength(0);
    }
}
