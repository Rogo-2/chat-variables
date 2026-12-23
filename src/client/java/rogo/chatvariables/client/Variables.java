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
        BUILT_IN.put("armor", () -> withPlayer(Variables::armor));
        BUILT_IN.put("looking_at", Variables::lookingAt);
        BUILT_IN.put("server", Variables::server);
        BUILT_IN.put("time", () -> LocalTime.now().format(TIME_FORMAT));
    }

    private Variables() {
    }

    public static Map<String, Supplier<@Nullable String>> builtIn() {
        return Collections.unmodifiableMap(BUILT_IN);
    }

    public static boolean isBuiltIn(String name) {
        return BUILT_IN.containsKey(name.toLowerCase(Locale.ROOT));
    }

    /** Value of a built-in or custom variable, or null if unknown / not available. */
    public static @Nullable String resolve(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        Supplier<@Nullable String> builtIn = BUILT_IN.get(key);
        if (builtIn != null) {
            try {
                return builtIn.get();
            } catch (Exception e) {
                ChatVariablesClient.LOGGER.warn("Couldn't work out variable {}", key, e);
                return null;
            }
        }
        return ModConfig.get().customVariables.get(key);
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

    /** Average durability of worn armor, e.g. "87%". */
    private static String armor(LocalPlayer player) {
        int remaining = 0;
        int max = 0;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = player.getItemBySlot(slot);
            if (!stack.isEmpty() && stack.isDamageableItem()) {
                remaining += stack.getMaxDamage() - stack.getDamageValue();
                max += stack.getMaxDamage();
            }
        }
        if (max == 0) return "no armor";
        return Math.round(remaining * 100.0 / max) + "%";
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
