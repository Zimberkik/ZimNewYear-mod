package com.zimberkik.zimnewyear.mixin;

import com.zimberkik.zimnewyear.ClientEvents;
import net.minecraft.client.gui.NewChatGui;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TranslationTextComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Locale;

@Mixin(NewChatGui.class)
public class ChatMixin {

    private static final String[] HIDE = {
            "local game hosted",
            "hosted on port",
            "opened to lan",
            "saved screenshot",
            "summoned new",
            "played sound",
            "stopped sound",
            "unknown or incomplete command",
            "unknown command",
            "see below for error",
            "incorrect argument",
            "--here",
            "-- here",
            "^^^",
            "/playsound",
            "/stopsound",
            "/summon firework_rocket"
    };

    // func_146227_a = addMessage(ITextComponent) в 1.16.5 (SRG-имя)
    @Inject(method = "func_146227_a(Lnet/minecraft/util/text/ITextComponent;)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void zim$filter(ITextComponent message, CallbackInfo ci) {
        if (zim$shouldHide(message)) {
            ci.cancel();
        }
    }

    private static boolean zim$shouldHide(ITextComponent message) {
        if (message instanceof TranslationTextComponent) {
            String key = ((TranslationTextComponent) message).getKey().toLowerCase(Locale.ROOT);

            if (key.startsWith("commands.publish.started")) {
                ClientEvents.setLanOpen(true);
            } else if (key.startsWith("commands.publish.failed")) {
                ClientEvents.setLanOpen(false);
            }

            if (key.startsWith("commands.publish.")
                    || key.startsWith("screenshot.")
                    || key.equals("commands.summon.success")
                    || key.startsWith("commands.playsound")
                    || key.startsWith("commands.stopsound")) {
                return true;
            }
        }
        String lower = message.getString().toLowerCase(Locale.ROOT);
        for (String h : HIDE) {
            if (lower.contains(h)) {
                return true;
            }
        }
        return false;
    }
}
