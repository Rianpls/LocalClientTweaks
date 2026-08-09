package com.rianpls.localclienttweaks.mixin;

import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatScreen.class)
public abstract class ChatScreenInputLimitMixin {
    @Shadow
    protected TextFieldWidget chatField;

    @Inject(method = "init", at = @At("TAIL"))
    private void lct$increaseInputLimit(CallbackInfo ci) {
        if (chatField != null) {
            // Raise client input limit so local commands like /chat can carry long formatted text.
            chatField.setMaxLength(32767);
        }
    }
}
