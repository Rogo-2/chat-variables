package rogo.chatvariables.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lists every built-in variable, lets the player pick how each one is written
 * (Value / Sentence / Custom) and shows a live preview. Doubles as the in-game list of variables.
 */
public class VariableFormatsScreen extends Screen {
    private static final int LABEL_COLOR = -6250336;
    private static final int VARIABLE_COLOR = 0xFF55FFFF;
    private static final int PREVIEW_COLOR = 0xFFAAAAAA;

    private static final int LIST_TOP = 40;
    private static final int ROW_HEIGHT = 24;
    private static final int LABEL_WIDTH = 84;
    private static final int MODE_WIDTH = 74;
    private static final int GAP = 4;
    private static final int TOTAL_WIDTH = 360;
    private static final int TEXT_WIDTH = TOTAL_WIDTH - LABEL_WIDTH - MODE_WIDTH - GAP * 2;

    private final Screen lastScreen;
    /** The settings screen's map; only written to when Done is pressed here. */
    private final Map<String, ModConfig.VariableFormat> target;
    /** Our own working copy, so Cancel can throw changes away. */
    private final Map<String, ModConfig.VariableFormat> working = new LinkedHashMap<>();
    private final List<String> names = new ArrayList<>(Variables.builtIn().keySet());
    private int page = 0;

    public VariableFormatsScreen(Screen lastScreen, Map<String, ModConfig.VariableFormat> target) {
        super(Component.literal("Variable formats"));
        this.lastScreen = lastScreen;
        this.target = target;
        for (String name : names) {
            ModConfig.VariableFormat format = target.get(name);
            working.put(name, format == null ? new ModConfig.VariableFormat() : format.copy());
        }
    }

    private int rowsPerPage() {
        return Math.max(1, (this.height - LIST_TOP - 60) / ROW_HEIGHT);
    }

    private int pageCount() {
        return Math.max(1, (names.size() + rowsPerPage() - 1) / rowsPerPage());
    }

    private int listLeft() {
        return this.width / 2 - TOTAL_WIDTH / 2;
    }

    @Override
    protected void init() {
        page = Math.min(page, pageCount() - 1);
        int left = listLeft();
        int first = page * rowsPerPage();
        int last = Math.min(names.size(), first + rowsPerPage());

        for (int i = first; i < last; i++) {
            String name = names.get(i);
            ModConfig.VariableFormat format = working.get(name);
            int y = LIST_TOP + (i - first) * ROW_HEIGHT;

            this.addRenderableWidget(CycleButton.builder(VariableFormatsScreen::modeLabel, format.mode)
                    .withValues(ModConfig.FormatMode.values())
                    .displayOnlyValue()
                    .create(left + LABEL_WIDTH + GAP, y, MODE_WIDTH, 20, Component.literal("Format"),
                            (button, value) -> {
                                format.mode = value;
                                this.rebuildWidgets(); // show or hide the custom text box
                            }));

            if (format.mode == ModConfig.FormatMode.CUSTOM) {
                EditBox box = new EditBox(this.font, left + LABEL_WIDTH + MODE_WIDTH + GAP * 2, y,
                        TEXT_WIDTH, 20, Component.literal("Custom text"));
                box.setMaxLength(200);
                box.setValue(format.custom);
                box.setHint(Component.literal("e.g. My ping: {}  ({} = value)"));
                box.setResponder(value -> format.custom = value);
                this.addRenderableWidget(box);
            }
        }

        int controlsY = LIST_TOP + rowsPerPage() * ROW_HEIGHT + 2;
        if (pageCount() > 1) {
            Button prev = this.addRenderableWidget(Button.builder(Component.literal("<"), b -> {
                page--;
                this.rebuildWidgets();
            }).bounds(left + TOTAL_WIDTH - 66, controlsY, 20, 20).build());
            prev.active = page > 0;

            Button next = this.addRenderableWidget(Button.builder(Component.literal(">"), b -> {
                page++;
                this.rebuildWidgets();
            }).bounds(left + TOTAL_WIDTH - 20, controlsY, 20, 20).build());
            next.active = page < pageCount() - 1;
        }

        this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> {
            target.clear();
            for (Map.Entry<String, ModConfig.VariableFormat> entry : working.entrySet()) {
                // only store the ones that aren't the default, keeps the config file tidy
                if (entry.getValue().mode != ModConfig.FormatMode.VALUE || !entry.getValue().custom.isEmpty()) {
                    target.put(entry.getKey(), entry.getValue());
                }
            }
            this.onClose();
        }).bounds(this.width / 2 - 154, this.height - 28, 150, 20).build());

        this.addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> this.onClose())
                .bounds(this.width / 2 + 4, this.height - 28, 150, 20).build());
    }

    private static Component modeLabel(ModConfig.FormatMode mode) {
        return Component.literal(switch (mode) {
            case VALUE -> "Value";
            case SENTENCE -> "Sentence";
            case CUSTOM -> "Custom";
        });
    }

    @Override
    public void onClose() {
        this.minecraft.gui.setScreen(this.lastScreen);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        int left = listLeft();
        ModConfig config = ModConfig.get();

        graphics.centeredText(this.font, this.title, this.width / 2, 12, -1);
        graphics.centeredText(this.font, Component.literal("How each variable is written when you send it"),
                this.width / 2, 24, LABEL_COLOR);

        int first = page * rowsPerPage();
        int last = Math.min(names.size(), first + rowsPerPage());
        for (int i = first; i < last; i++) {
            String name = names.get(i);
            ModConfig.VariableFormat format = working.get(name);
            int y = LIST_TOP + (i - first) * ROW_HEIGHT;

            // variable name, in the player's chosen style
            String label = this.font.plainSubstrByWidth(config.style.format(name), LABEL_WIDTH);
            graphics.text(this.font, Component.literal(label), left + 1, y + 6, VARIABLE_COLOR);

            // live preview (the custom text box takes this spot when Custom is chosen)
            if (format.mode != ModConfig.FormatMode.CUSTOM) {
                String value = Variables.rawValue(name);
                String preview = value == null ? "- (join a world to see it)" : "→ " + Variables.applyFormat(name, value, format);
                preview = this.font.plainSubstrByWidth(preview, TEXT_WIDTH);
                graphics.text(this.font, Component.literal(preview),
                        left + LABEL_WIDTH + MODE_WIDTH + GAP * 2 + 2, y + 6, PREVIEW_COLOR);
            }
        }

        if (pageCount() > 1) {
            int controlsY = LIST_TOP + rowsPerPage() * ROW_HEIGHT + 2;
            graphics.centeredText(this.font, Component.literal((page + 1) + "/" + pageCount()),
                    left + TOTAL_WIDTH - 33, controlsY + 6, LABEL_COLOR);
        }
    }
}
