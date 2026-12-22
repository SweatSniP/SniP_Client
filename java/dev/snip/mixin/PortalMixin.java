package dev.snip.mixin;

import dev.snip.SnipClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets inventories, menus and chat stay open while you stand in a nether portal. */
@Mixin(targets = "net.minecraft.client.gui.screens.Screen")
public abstract class PortalMixin {
    @Inject(method = "isAllowedInPortal()Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void snip$allowInPortal(CallbackInfoReturnable<Boolean> cir) {
        if (SnipClient.config != null && SnipClient.config.portalScreens) cir.setReturnValue(true);
    }
}
