package rogo.chatvariables.client;

import java.util.regex.Pattern;

/**
 * How variables are written in chat. Players pick one in the settings.
 * Only known variable names are ever replaced, so normal chat like "<3" is safe.
 */
public enum VariableStyle {
    ANGLE("<", ">"),
    CURLY("{", "}"),
    PERCENT("%", "%"),
    SQUARE("[", "]"),
    COLON(":", ":"),
    DOLLAR("$", ""),
    DOLLAR_CURLY("${", "}"),
    DOUBLE_CURLY("{{", "}}"),
    HASH("#", "");

    public final String prefix;
    public final String suffix;
    private final Pattern pattern;

    VariableStyle(String prefix, String suffix) {
        this.prefix = prefix;
        this.suffix = suffix;
        // group 1: optional backslash (escape), group 2: the variable name
        String end = suffix.isEmpty() ? "" : Pattern.quote(suffix);
        this.pattern = Pattern.compile("(\\\\)?" + Pattern.quote(prefix) + "([A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)?)" + end);
    }

    public Pattern pattern() {
        return pattern;
    }

    /** "xyz" -> "<xyz>" (or whatever this style looks like) */
    public String format(String name) {
        return prefix + name + suffix;
    }

    public VariableStyle next() {
        VariableStyle[] all = values();
        return all[(ordinal() + 1) % all.length];
    }

    /** Finds a style by its example, e.g. "<xyz>" or "%xyz%", or by its enum name. */
    public static VariableStyle fromInput(String input) {
        String trimmed = input.trim();
        for (VariableStyle style : values()) {
            if (style.format("xyz").equalsIgnoreCase(trimmed) || style.name().equalsIgnoreCase(trimmed)) {
                return style;
            }
        }
        return null;
    }
}
