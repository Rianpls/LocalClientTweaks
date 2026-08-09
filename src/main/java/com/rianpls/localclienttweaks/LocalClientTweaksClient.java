package com.rianpls.localclienttweaks;

import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class LocalClientTweaksClient implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("localclienttweaks");
    private static final Text PREFIX = Text.literal("[LCT] ").formatted(Formatting.GRAY);

    private static ModState state;

    @Override
    public void onInitializeClient() {
        state = ModState.load();
        LocalCommandHandler.register();
        LOGGER.info("Local Client Tweaks initialized");
    }

    public static ModState getState() {
        return state;
    }

    public static void notify(Text message) {
        if (state != null && state.isShowAllMessages()) {
            notifyForce(message);
        }
    }

    public static void notifyForce(Text message) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.inGameHud == null) {
            return;
        }

        NicknameService.withReplacementsSuppressed(
            () -> client.inGameHud.getChatHud().addMessage(PREFIX.copy().append(message)));
    }
}
