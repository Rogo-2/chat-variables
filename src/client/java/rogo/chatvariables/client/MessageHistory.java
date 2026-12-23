package rogo.chatvariables.client;

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Remembers your last chat message, your last command and who last sent you a private message,
 * for the variables <last_sent>, <last_cmd> and <last_pm>.
 * Kept in memory only: nothing is saved to disk.
 */
public final class MessageHistory {
    private static @Nullable String lastSent;
    private static @Nullable String lastCommand;
    private static @Nullable String lastPmSender;

    /** Optional rank tags in front of a name, like "[VIP] " or "[MVP+] ". */
    private static final String RANKS = "(?:\\[[^\\]]*\\] ?)*";
    private static final String NAME = "([A-Za-z0-9_]{1,16})";
    private static final String ARROW = " ?(?:->|→|➜|»|>>) ?";

    /** Common ways servers show an incoming private message. */
    private static final List<Pattern> PM_PATTERNS = List.of(
            // vanilla: "Steve whispers to you: hi"
            Pattern.compile("^" + RANKS + NAME + " whispers to you:", Pattern.CASE_INSENSITIVE),
            // Essentials and many others: "[Steve -> me] hi"
            Pattern.compile("^\\[" + RANKS + NAME + ARROW + "(?:me|you)\\]", Pattern.CASE_INSENSITIVE),
            // "Steve -> me: hi"
            Pattern.compile("^" + RANKS + NAME + ARROW + "(?:me|you)\\b", Pattern.CASE_INSENSITIVE),
            // Hypixel style: "From [MVP+] Steve: hi"
            Pattern.compile("^From " + RANKS + NAME + ":", Pattern.CASE_INSENSITIVE)
    );

    /** Removes old-style colour codes like "§a". */
    private static final Pattern COLOR_CODES = Pattern.compile("§.");

    private MessageHistory() {
    }

    public static void register() {
        // signed /msg on vanilla-style servers
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, boundType, timestamp) -> {
            if (boundType.chatType().is(ChatType.MSG_COMMAND_INCOMING)) {
                String name = lastName(boundType.name().getString());
                if (name != null) lastPmSender = name;
            }
        });

        // most servers send private messages as plain system messages
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay) return;
            String sender = findPmSender(message);
            if (sender != null) lastPmSender = sender;
        });
    }

    static @Nullable String findPmSender(Component message) {
        String text = COLOR_CODES.matcher(message.getString()).replaceAll("").strip();
        for (Pattern pattern : PM_PATTERNS) {
            Matcher matcher = pattern.matcher(text);
            if (matcher.find()) return matcher.group(1);
        }
        return null;
    }

    /** The last name-looking word of a display name, so "[VIP] Steve" gives "Steve". */
    private static @Nullable String lastName(String displayName) {
        Matcher matcher = Pattern.compile("[A-Za-z0-9_]{1,16}").matcher(displayName);
        String found = null;
        while (matcher.find()) found = matcher.group();
        return found;
    }

    public static void recordChat(String message) {
        lastSent = message;
    }

    /** Commands come in without the slash. */
    public static void recordCommand(String command) {
        lastCommand = "/" + command;
    }

    public static @Nullable String lastSent() {
        return lastSent;
    }

    public static @Nullable String lastCommand() {
        return lastCommand;
    }

    public static @Nullable String lastPmSender() {
        return lastPmSender;
    }
}
