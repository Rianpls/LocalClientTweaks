package com.rianpls.localclienttweaks.mixin;

import com.rianpls.localclienttweaks.NicknameService;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(net.minecraft.client.gui.hud.ChatHud.class)
public abstract class ChatHudMessageMixin {
    // addMessage(Text) delegates to this overload, so hooking both would apply replacements twice.
    @ModifyVariable(
        method = "addMessage(Lnet/minecraft/text/Text;Lnet/minecraft/network/message/MessageSignatureData;Lnet/minecraft/client/gui/hud/MessageIndicator;)V",
        at = @At("HEAD"),
        argsOnly = true
    )
    private Text lct$replaceNicknames(Text message) {
        return NicknameService.applyToChatMessage(message);
    }
}
