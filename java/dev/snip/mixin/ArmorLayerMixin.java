package dev.snip.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.snip.ArmorHider;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Skips drawing worn armor when "Invisible armor" is on. If this method can't be found in some version of the
 * game the injection is skipped quietly (require = 0) and nothing else changes.
 */
@Mixin(HumanoidArmorLayer.class)
public abstract class ArmorLayerMixin {
    @Inject(
        method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/HumanoidRenderState;FF)V",
        at = @At("HEAD"), cancellable = true, require = 0)
    private void snip$hideArmor(PoseStack poseStack, SubmitNodeCollector collector, int light, HumanoidRenderState state,
                                float yRot, float xRot, CallbackInfo ci) {
        if (ArmorHider.hide(state)) ci.cancel();
    }
}
