package rogo.chatvariables.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * All built-in variables, plus lookup of the player's custom ones.
 * Every value is worked out at the moment the message is sent.
 */
public final class Variables {
    /** Variable names: lowercase letters, numbers and underscores. */
    public static final Pattern NAME_PATTERN = Pattern.compile("[a-z0-9_]{1,32}");

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    /** name -> how to get its value. A value of null means "not available right now". */
    private static final Map<String, Supplier<@Nullable String>> BUILT_IN = new LinkedHashMap<>();

    static {
        BUILT_IN.put("xyz", () -> coordinates(false));
        BUILT_IN.put("x", () -> withPlayer(p -> coordinate(p.getX())));
        BUILT_IN.put("y", () -> withPlayer(p -> coordinate(p.getY())));
        BUILT_IN.put("z", () -> withPlayer(p -> coordinate(p.getZ())));
        BUILT_IN.put("dim", Variables::dimension);
        BUILT_IN.put("biome", Variables::biome);
        BUILT_IN.put("health", () -> withPlayer(p -> number(p.getHealth())));
        BUILT_IN.put("hunger", () -> withPlayer(p -> String.valueOf(p.getFoodData().getFoodLevel())));
        BUILT_IN.put("ping", Variables::ping);
        BUILT_IN.put("fps", () -> String.valueOf(Minecraft.getInstance().getFps()));
        BUILT_IN.put("held", () -> withPlayer(p -> itemName(p.getMainHandItem())));
        BUILT_IN.put("offhand", () -> withPlayer(p -> itemName(p.getOffhandItem())));
        BUILT_IN.put("totems", () -> withPlayer(p -> String.valueOf(countTotems(p))));
        BUILT_IN.put("armor", () -> withPlayer(Variables::armorAll));
        BUILT_IN.put("armor_helmet", () -> withPlayer(p -> pieceDurability(p.getItemBySlot(EquipmentSlot.HEAD))));
        BUILT_IN.put("armor_chest", () -> withPlayer(p -> pieceDurability(p.getItemBySlot(EquipmentSlot.CHEST))));
        BUILT_IN.put("armor_legs", () -> withPlayer(p -> pieceDurability(p.getItemBySlot(EquipmentSlot.LEGS))));
        BUILT_IN.put("armor_boots", () -> withPlayer(p -> pieceDurability(p.getItemBySlot(EquipmentSlot.FEET))));
        BUILT_IN.put("looking_at", Variables::lookingAt);
        BUILT_IN.put("look_xyz", Variables::lookXyz);
        BUILT_IN.put("server", Variables::server);
        BUILT_IN.put("time", () -> LocalTime.now().format(TIME_FORMAT));
        BUILT_IN.put("me", () -> Minecraft.getInstance().getUser().getName());
        BUILT_IN.put("last_pm", MessageHistory::lastPmSender);
        BUILT_IN.put("last_sent", MessageHistory::lastSent);
        BUILT_IN.put("last_cmd", MessageHistory::lastCommand);
    }

    /** Sentence versions: value -> sentence. */
    private static final Map<String, java.util.function.UnaryOperator<String>> SENTENCES = new LinkedHashMap<>();

    static {
        SENTENCES.put("xyz", v -> "I'm at " + v);
        SENTENCES.put("x", v -> "My X is " + v);
        SENTENCES.put("y", v -> "My Y is " + v);
        SENTENCES.put("z", v -> "My Z is " + v);
        SENTENCES.put("dim", v -> "I'm in the " + v);
        SENTENCES.put("biome", v -> "I'm in a " + v + " biome");
        SENTENCES.put("health", v -> "I have " + v + " health");
        SENTENCES.put("hunger", v -> "My hunger is " + v);
        SENTENCES.put("ping", v -> "My ping is " + v);
        SENTENCES.put("fps", v -> "I'm getting " + v + " FPS");
        SENTENCES.put("held", v -> v.equals("nothing") ? "I'm not holding anything" : "I'm holding " + v);
        SENTENCES.put("offhand", v -> v.equals("nothing") ? "My offhand is empty" : "I have " + v + " in my offhand");
        SENTENCES.put("totems", v -> "I have " + v + (v.equals("1") ? " totem" : " totems"));
        SENTENCES.put("armor", v -> v.equals("no armor") ? "I have no armor on" : "My armor: " + v);
        SENTENCES.put("armor_helmet", v -> v.equals("none") ? "I have no helmet on" : "My helmet is at " + v);
        SENTENCES.put("armor_chest", v -> v.equals("none") ? "I have no chestplate on" : "My chestplate is at " + v);
        SENTENCES.put("armor_legs", v -> v.equals("none") ? "I have no leggings on" : "My leggings are at " + v);
        SENTENCES.put("armor_boots", v -> v.equals("none") ? "I have no boots on" : "My boots are at " + v);
        SENTENCES.put("looking_at", v -> v.equals("nothing") ? "I'm not looking at anything" : "I'm looking at " + v);
        SENTENCES.put("server", v -> "I'm on " + v);
        SENTENCES.put("time", v -> "It's " + v + " for me");
        SENTENCES.put("look_xyz", v -> "Look at " + v);
        SENTENCES.put("me", v -> "My name is " + v);
    }

    private Variables() {
    }

    /** "I have 7 totems" for the value "7". */
    public static String sentence(String name, String value) {
        java.util.function.UnaryOperator<String> maker = SENTENCES.get(name);
        return maker == null ? value : maker.apply(value);
    }

    /** Applies a format: plain value, sentence, or custom text with {} for the value. */
    public static String applyFormat(String name, String value, ModConfig.VariableFormat format) {
        return switch (format.mode) {
            case VALUE -> value;
            case SENTENCE -> sentence(name, value);
            case CUSTOM -> format.custom.isBlank() ? value : format.custom.replace("{}", value);
        };
    }

    /** The raw value of a built-in variable, e.g. "7" for totems. Null if unknown or not available. */
    public static @Nullable String rawValue(String name) {
        Supplier<@Nullable String> builtIn = BUILT_IN.get(name);
        if (builtIn == null) return null;
        try {
            return builtIn.get();
        } catch (Exception e) {
            ChatVariablesClient.LOGGER.warn("Couldn't work out variable {}", name, e);
            return null;
        }
    }

    public static Map<String, Supplier<@Nullable String>> builtIn() {
        return Collections.unmodifiableMap(BUILT_IN);
    }

    public static boolean isBuiltIn(String name) {
        return BUILT_IN.containsKey(name.toLowerCase(Locale.ROOT));
    }

    /**
     * What a variable turns into when sent, e.g. "totems" -> "I have 7 totems" (if set to Sentence).
     * With short forms on, "totems.value" and "totems.sentence" always give that version.
     * Null if the name is unknown or the value isn't available right now.
     */
    public static @Nullable String resolve(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        ModConfig config = ModConfig.get();

        int dot = key.indexOf('.');
        if (dot >= 0) {
            if (!config.shortForms) return null;
            String base = key.substring(0, dot);
            String form = key.substring(dot + 1);
            if (!BUILT_IN.containsKey(base)) return null;
            String value = rawValue(base);
            if (value == null) return null;
            return switch (form) {
                case "value" -> value;
                case "sentence" -> sentence(base, value);
                default -> null;
            };
        }

        if (BUILT_IN.containsKey(key)) {
            String value = rawValue(key);
            return value == null ? null : applyFormat(key, value, config.formatOf(key));
        }
        return config.customVariables.get(key);
    }

    // ---------------------------------------------------------------- values

    /** "103 64 -1034", optionally with " (Nether)" at the end. */
    public static @Nullable String coordinates(boolean withDimension) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return null;
        String coords = coordinate(p.getX()) + " " + coordinate(p.getY()) + " " + coordinate(p.getZ());
        if (withDimension) {
            String dim = dimension();
            if (dim != null) coords += " (" + dim + ")";
        }
        return coords;
    }

    private static String coordinate(double value) {
        if (ModConfig.get().coordinateFormat == ModConfig.CoordinateFormat.EXACT) {
            return String.format(Locale.ROOT, "%.2f", value);
        }
        return String.valueOf((int) Math.floor(value));
    }

    private static @Nullable String dimension() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        String path = mc.level.dimension().identifier().getPath();
        return switch (path) {
            case "overworld" -> "Overworld";
            case "the_nether" -> "Nether";
            case "the_end" -> "End";
            default -> capitalize(path.replace('_', ' '));
        };
    }

    private static @Nullable String biome() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return null;
        BlockPos pos = p.blockPosition();
        return mc.level.getBiome(pos.getX(), pos.getY(), pos.getZ()).unwrapKey()
                .map(key -> {
                    Identifier id = key.identifier();
                    // uses the game's language, e.g. "Soul Sand Valley"
                    return Component.translatable(Util.makeDescriptionId("biome", id)).getString();
                })
                .orElse(null);
    }

    private static @Nullable String ping() {
        Minecraft mc = Minecraft.getInstance();
        ClientPacketListener connection = mc.getConnection();
        if (connection == null || mc.player == null) return null;
        PlayerInfo info = connection.getPlayerInfo(mc.player.getUUID());
        return info == null ? null : info.getLatency() + "ms";
    }

    private static String itemName(ItemStack stack) {
        return stack.isEmpty() ? "nothing" : stack.getHoverName().getString();
    }

    private static int countTotems(LocalPlayer player) {
        Inventory inventory = player.getInventory();
        int count = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.getItem() == Items.TOTEM_OF_UNDYING) count += stack.getCount();
        }
        return count;
    }

    /** Every armor piece, e.g. "Helmet 100%, Chest 100%, Legs 100%, Boots 5%". */
    private static String armorAll(LocalPlayer player) {
        String[] labels = {"Helmet", "Chest", "Legs", "Boots"};
        StringBuilder result = new StringBuilder();
        boolean wearingAnything = false;

        for (int i = 0; i < ARMOR_SLOTS.length; i++) {
            ItemStack stack = player.getItemBySlot(ARMOR_SLOTS[i]);
            String label = labels[i];
            if (ARMOR_SLOTS[i] == EquipmentSlot.CHEST && stack.getItem() == Items.ELYTRA) label = "Elytra";
            if (!stack.isEmpty()) wearingAnything = true;

            if (result.length() > 0) result.append(", ");
            result.append(label).append(' ').append(pieceDurability(stack));
        }
        return wearingAnything ? result.toString() : "no armor";
    }

    /** One piece: "87%", "none" if the slot is empty, or the item's name if it can't break (e.g. a pumpkin). */
    private static String pieceDurability(ItemStack stack) {
        if (stack.isEmpty()) return "none";
        if (!stack.isDamageableItem() || stack.getMaxDamage() <= 0) return stack.getHoverName().getString();
        int remaining = stack.getMaxDamage() - stack.getDamageValue();
        return Math.round(remaining * 100.0 / stack.getMaxDamage()) + "%";
    }

    private static @Nullable String lookingAt() {
        Minecraft mc = Minecraft.getInstance();
        HitResult hit = mc.hitResult;
        if (hit == null || mc.level == null) return null;
        if (hit.getType() == HitResult.Type.BLOCK && hit instanceof BlockHitResult blockHit) {
            return mc.level.getBlockState(blockHit.getBlockPos()).getBlock().getName().getString();
        }
        if (hit.getType() == HitResult.Type.ENTITY && hit instanceof EntityHitResult entityHit) {
            return entityHit.getEntity().getName().getString();
        }
        return "nothing";
    }

    /** Coordinates of the block you're looking at, up to 128 blocks away. */
    private static @Nullable String lookXyz() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return null;
        HitResult hit = player.pick(128.0, 1.0F, false);
        if (!(hit instanceof BlockHitResult blockHit) || hit.getType() != HitResult.Type.BLOCK) return "nothing";
        BlockPos pos = blockHit.getBlockPos();
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    private static @Nullable String server() {
        Minecraft mc = Minecraft.getInstance();
        ServerData server = mc.getCurrentServer();
        if (server != null) return server.ip;
        if (mc.isLocalServer()) return "Singleplayer";
        return null;
    }

    // ---------------------------------------------------------------- helpers

    private static @Nullable String withPlayer(java.util.function.Function<LocalPlayer, String> getter) {
        LocalPlayer p = Minecraft.getInstance().player;
        return p == null ? null : getter.apply(p);
    }

    /** 18.0 -> "18", 17.5 -> "17.5" */
    private static String number(float value) {
        if (value == Math.floor(value)) return String.valueOf((int) value);
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static String capitalize(String text) {
        if (text.isEmpty()) return text;
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }
}
