package dev.snip.mixin;

import dev.snip.Modules;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Exact (non whole number) zoom: divides the field of view while zooming. */
@Mixin(targets = "net.minecraft.client.renderer.GameRenderer")
public abstract class FovMixin {
    @Inject(method = "getFov(Lnet/minecraft/client/Camera;FZ)F", at = @At("RETURN"), cancellable = true, require = 0)
    private void snip$zoom(Camera camera, float partial, boolean useOption, CallbackInfoReturnable<Float> cir) {
        Modules.fovMixinSeen = true;
        double z = Modules.zoomFactor();
        if (z > 1.0001) cir.setReturnValue((float) Math.max(0.5, cir.getReturnValueF() / z));
    }
}
