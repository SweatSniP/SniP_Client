package dev.snip.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.snip.SnipClient;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Low fire: the burning overlay sits lower on the screen so you can see. */
@Mixin(targets = "net.minecraft.client.renderer.ScreenEffectRenderer")
public abstract class FireMixin {
    @Inject(method = "renderFire(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;)V",
        at = @At("HEAD"), require = 0)
    private static void snip$lowFire(PoseStack pose, MultiBufferSource buffers, TextureAtlasSprite sprite, CallbackInfo ci) {
        if (SnipClient.config != null && SnipClient.config.fireLow > 0) pose.translate(0f, -SnipClient.config.fireLow * 0.006f, 0f);
    }
}
