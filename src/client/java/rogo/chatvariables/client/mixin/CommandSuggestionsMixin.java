package rogo.chatvariables.client.mixin;

import com.mojang.brigadier.suggestion.Suggestions;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rogo.chatvariables.client.VariableSuggestions;

import java.util.concurrent.CompletableFuture;

/**
 * Minecraft's suggestion box (the popup above the chat box) is used for normal chat too.
 * Right after it updates, we check if the player is typing a variable and, if so,
 * swap in our variables as the suggestions.
 */
@Mixin(CommandSuggestions.class)
public abstract class CommandSuggestionsMixin {
    @Shadow @Final private EditBox input;
    @Shadow @Final private boolean commandsOnly;
    @Shadow private CompletableFuture<Suggestions> pendingSuggestions;
    @Shadow private boolean keepSuggestions;
    @Shadow private boolean currentParseIsCommand;

    @Shadow
    public abstract void showSuggestions(boolean narrateFirstSuggestion);

    @Inject(method = "updateCommandInfo", at = @At("TAIL"))
    private void chatvariables$suggestVariables(CallbackInfo ci) {
        // command blocks etc. only take commands; and don't interfere while Tab-cycling
        if (this.commandsOnly || this.keepSuggestions || this.currentParseIsCommand) return;

        VariableSuggestions.Result result =
                VariableSuggestions.suggest(this.input.getValue(), this.input.getCursorPosition());
        if (result == null) return;

        this.pendingSuggestions = result.suggestions();
        if (result.showNow()) {
            this.showSuggestions(false);
        }
    }
}
