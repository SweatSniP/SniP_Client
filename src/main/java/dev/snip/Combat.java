package dev.snip;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Auto Totem and Auto Crystal. Both use the normal inventory-click, use-item and attack actions at the
 * delays you set in the Combat tab. Nothing here randomises or disguises what it does.
 */
public final class Combat {
    private Combat() {}

    private static int totemCd, placeCd, breakCd;

    public static void tick(Minecraft mc, SnipConfig c) {
        if (mc.player == null || mc.level == null || mc.gameMode == null) return;
        if (mc.screen != null || Freecam.active()) return;
        if (c.autoTotem) totem(mc, c);
        if (c.autoCrystal) crystal(mc, c);
    }

    // ---------- auto totem ----------

    private static void totem(Minecraft mc, SnipConfig c) {
        LocalPlayer p = mc.player;
        if (totemCd > 0) {
            totemCd--;
            return;
        }
        if (p.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) return;
        if (c.totemHealth > 0 && p.getHealth() > c.totemHealth) return;

        InventoryMenu menu = p.inventoryMenu;
        int slot = -1;
        for (int i = 9; i <= 44; i++) { // main inventory 9-35, hotbar 36-44
            if (menu.getSlot(i).getItem().is(Items.TOTEM_OF_UNDYING)) {
                slot = i;
                break;
            }
        }
        if (slot < 0) return;

        // SWAP with button 40 swaps the clicked slot with the offhand.
        mc.gameMode.handleInventoryMouseClick(menu.containerId, slot, 40, ClickType.SWAP, p);
        totemCd = c.totemDelay;
    }

    // ---------- auto crystal ----------

    private static void crystal(Minecraft mc, SnipConfig c) {
        LocalPlayer p = mc.player;
        ClientLevel lvl = mc.level;
        if (placeCd > 0) placeCd--;
        if (breakCd > 0) breakCd--;
        if (p.getHealth() < c.crystalMinHealth) return;

        Player target = null;
        double best = (double) c.crystalRange * c.crystalRange;
        for (Player o : lvl.players()) {
            if (o == p || !o.isAlive() || o.isSpectator()) continue;
            double d = p.distanceToSqr(o);
            if (d < best) {
                best = d;
                target = o;
            }
        }
        if (target == null) return;

        Vec3 eye = p.getEyePosition();
        double reach = c.builderReach / 10.0;
        double selfMin = (double) c.crystalSelfDist * c.crystalSelfDist;

        // break: hit the nearest crystal that is in reach, near the target and not right next to you
        if (breakCd == 0) {
            EndCrystal pick = null;
            double bestD = Double.MAX_VALUE;
            for (Entity e : lvl.entitiesForRendering()) {
                if (!(e instanceof EndCrystal ec) || !ec.isAlive()) continue;
                double d = eye.distanceToSqr(ec.position());
                if (d > reach * reach || p.distanceToSqr(ec) < selfMin) continue;
                if (ec.distanceToSqr(target) > 36) continue;
                if (d < bestD) {
                    bestD = d;
                    pick = ec;
                }
            }
            if (pick != null) {
                mc.gameMode.attack(p, pick);
                p.swing(InteractionHand.MAIN_HAND);
                breakCd = c.crystalBreakDelay;
                return;
            }
        }

        // place: on obsidian/bedrock with two free blocks above, close to the target
        if (placeCd == 0) {
            InteractionHand hand = null;
            if (p.getMainHandItem().is(Items.END_CRYSTAL)) hand = InteractionHand.MAIN_HAND;
            else if (p.getOffhandItem().is(Items.END_CRYSTAL)) hand = InteractionHand.OFF_HAND;
            else if (c.crystalSwitch) {
                for (int i = 0; i < 9; i++) {
                    if (p.getInventory().getItem(i).is(Items.END_CRYSTAL)) {
                        p.getInventory().setSelectedSlot(i);
                        hand = InteractionHand.MAIN_HAND;
                        break;
                    }
                }
            }
            if (hand == null) return;

            BlockPos tp = target.blockPosition();
            BlockPos bestBase = null;
            double bestScore = -1e9;
            for (int dx = -4; dx <= 4; dx++) {
                for (int dy = -3; dy <= 1; dy++) {
                    for (int dz = -4; dz <= 4; dz++) {
                        BlockPos base = tp.offset(dx, dy, dz);
                        BlockState bs = lvl.getBlockState(base);
                        if (!bs.is(Blocks.OBSIDIAN) && !bs.is(Blocks.BEDROCK)) continue;
                        if (!lvl.getBlockState(base.above()).isAir() || !lvl.getBlockState(base.above(2)).isAir()) continue;

                        Vec3 cpos = new Vec3(base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5);
                        if (eye.distanceToSqr(cpos) > reach * reach) continue;
                        double dSelf = p.position().distanceTo(cpos);
                        if (dSelf * dSelf < selfMin) continue;
                        double dTarget = target.position().distanceTo(cpos);
                        if (dTarget > 5.5) continue;
                        if (!lvl.getEntitiesOfClass(Entity.class, new AABB(base.above())).isEmpty()) continue;

                        double score = -dTarget + 0.25 * dSelf;
                        if (score > bestScore) {
                            bestScore = score;
                            bestBase = base;
                        }
                    }
                }
            }
            if (bestBase != null) {
                BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(bestBase).add(0, 0.5, 0), Direction.UP, bestBase, false);
                mc.gameMode.useItemOn(p, hand, hit);
                p.swing(hand);
                placeCd = c.crystalPlaceDelay;
            }
        }
    }
}
