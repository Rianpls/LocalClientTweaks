package com.rianpls.localclienttweaks.mixin;

import com.rianpls.localclienttweaks.LegacyFormatting;
import com.rianpls.localclienttweaks.LocalChatCommandParser;
import com.rianpls.localclienttweaks.LocalCommandHandler;
import com.rianpls.localclienttweaks.LocalCommandNames;
import com.rianpls.localclienttweaks.LocalClientTweaksClient;
import com.rianpls.localclienttweaks.NicknameService;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.gui.hud.ChatHudLine;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {
    @Inject(method = "sendMessage", at = @At("HEAD"), cancellable = true)
    private void lct$handleRawChatMessage(String chatText, boolean addToHistory, CallbackInfo ci) {
        String rawMessage = LocalChatCommandParser.extractRawMessage(chatText);
        if (rawMessage == null) {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.inGameHud == null) {
            ci.cancel();
            return;
        }

        if (addToHistory) {
            client.inGameHud.getChatHud().addToMessageHistory(chatText == null ? "" : chatText.trim());
        }

        if (rawMessage.isEmpty()) {
            NicknameService.withReplacementsSuppressed(() -> client.inGameHud.getChatHud()
                .addMessage(Text.literal("Usage: /lct chat <message>").formatted(Formatting.RED)));
            ci.cancel();
            return;
        }

        LocalCommandHandler.showLocalChatMessage(rawMessage);
        ci.cancel();
    }

    @Inject(method = "normalize", at = @At("HEAD"), cancellable = true)
    private void lct$preserveLocalCommandLength(String input, CallbackInfoReturnable<String> cir) {
        if (!LocalCommandNames.isLocalCommandInput(input)) {
            return;
        }

        cir.setReturnValue(input == null ? "" : input.trim());
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void lct$copyChatLine(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT || !Screen.hasShiftDown()) {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.inGameHud == null) {
            return;
        }

        ChatHud chatHud = client.inGameHud.getChatHud();
        ChatHudAccessor accessor = (ChatHudAccessor) chatHud;

        int lineIndex = accessor.lct$getMessageLineIndex(
            accessor.lct$toChatLineX(mouseX),
            accessor.lct$toChatLineY(mouseY)
        );

        List<ChatHudLine.Visible> visibleMessages = accessor.lct$getVisibleMessages();
        if (lineIndex < 0 || lineIndex >= visibleMessages.size()) {
            return;
        }

        ChatHudLine.Visible line = visibleMessages.get(lineIndex);
        // Ctrl+Shift copies the plain text, Shift alone keeps the & codes.
        boolean plain = Screen.hasControlDown();
        String serialized = plain
            ? LegacyFormatting.toPlain(line.content())
            : LegacyFormatting.toLegacy(line.content());
        if (serialized.isEmpty()) {
            return;
        }

        client.keyboard.setClipboard(serialized);
        LocalClientTweaksClient.notify(Text.literal(plain
            ? "Chat line copied (plain)."
            : "Chat line copied."));
        cir.setReturnValue(true);
    }
}
