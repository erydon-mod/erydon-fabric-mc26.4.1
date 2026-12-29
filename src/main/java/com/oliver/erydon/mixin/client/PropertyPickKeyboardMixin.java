package com.oliver.erydon.mixin.client;

import com.oliver.erydon.client.ErydonPropertyPickGesture;
import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class PropertyPickKeyboardMixin {
    @Inject(method = "keyPress", at = @At("HEAD"))
    private void erydon$copyConfiguredBlock(long window, int action, net.minecraft.client.input.KeyEvent event, CallbackInfo ci) {
        ErydonPropertyPickGesture.key(window, event.key(), action, event.modifiers());
    }
}
