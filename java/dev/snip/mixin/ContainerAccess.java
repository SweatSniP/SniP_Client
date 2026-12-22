package dev.snip.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets SniP read where the inventory window sits on screen. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerAccess {
    @Accessor("leftPos")
    int snip$left();

    @Accessor("topPos")
    int snip$top();
}
