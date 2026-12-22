package dev.snip.mixin;

import dev.snip.ArmorHider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Remembers which render state belongs to the local player, so "only my armor" can be told apart. */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingRenderMixin {
    @Inject(
        method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
        at = @At("TAIL"), require = 0)
    private void snip$mark(LivingEntity entity, LivingEntityRenderState state, float partialTick, CallbackInfo ci) {
        ArmorHider.mark(entity, state);
    }
}
