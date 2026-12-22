package dev.snip.mixin;

import dev.snip.Modules;
import dev.snip.SnipClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hotbar scroll stop: scrolling past the first or last slot does not wrap around. */
@Mixin(targets = "net.minecraft.client.ScrollWheelHandler")
public abstract class HotbarScrollMixin {
    @Inject(method = "getNextScrollWheelSelection(DII)I", at = @At("HEAD"), cancellable = true, require = 0)
    private static void snip$stop(double wheel, int selected, int count, CallbackInfoReturnable<Integer> cir) {
        if (SnipClient.config == null || !SnipClient.config.hotbarStop || Modules.zoomHeld) return;
        int dir = wheel > 0 ? -1 : (wheel < 0 ? 1 : 0);
        cir.setReturnValue(Math.max(0, Math.min(count - 1, selected + dir)));
    }
}
