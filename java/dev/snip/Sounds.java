package dev.snip;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** Plays the client sounds (menu clicks, hit and kill sounds, warnings). All are built-in Minecraft sounds. */
public final class Sounds {
    private Sounds() {}

    public static final int CLICK = 0, TOGGLE = 1, HIT = 2, KILL = 3, WARN = 4, PICK = 5;

    public static final String[] EVENTS = {"Menu click", "Toggle on / off", "Hit sound", "Kill sound", "Low health warning", "Item pickup"};

    /** Display name, sound id. */
    public static final String[][] CHOICES = {
        {"Click", "minecraft:ui.button.click"},
        {"Soft click", "minecraft:block.lever.click"},
        {"Pling", "minecraft:block.note_block.pling"},
        {"Bell", "minecraft:block.note_block.bell"},
        {"Chime", "minecraft:block.note_block.chime"},
        {"XP orb", "minecraft:entity.experience_orb.pickup"},
        {"Bit", "minecraft:block.note_block.bit"},
        {"Level up", "minecraft:entity.player.levelup"},
        {"Arrow hit", "minecraft:entity.arrow.hit_player"},
        {"Harp", "minecraft:block.note_block.harp"},
        {"Bass drum", "minecraft:block.note_block.basedrum"},
        {"Cow bell", "minecraft:block.note_block.cow_bell"},
        {"Xylophone", "minecraft:block.note_block.xylophone"},
        {"Crit", "minecraft:entity.player.attack.crit"},
        {"Strong hit", "minecraft:entity.player.attack.strong"},
        {"Item pop", "minecraft:entity.item.pickup"},
        {"Amethyst", "minecraft:block.amethyst_block.chime"},
        {"Anvil", "minecraft:block.anvil.land"},
        {"Firework", "minecraft:entity.firework_rocket.blast"},
        {"Villager no", "minecraft:entity.villager.no"},
    };

    public static void play(int event) {
        play(event, 1f);
    }

    public static void play(int event, float pitchMul) {
        SnipConfig c = SnipClient.config;
        if (c == null || !c.sndOn || event < 0 || event >= c.sndEn.length || !c.sndEn[event]) return;
        playRaw(c.sndSel[event], c.sndPitch[event] / 100f * pitchMul);
    }

    /** Plays a choice at the saved volume, ignoring the on/off switch (for the Test buttons). */
    public static void playRaw(int choice, float pitch) {
        SnipConfig c = SnipClient.config;
        Minecraft mc = Minecraft.getInstance();
        try {
            int i = Math.floorMod(choice, CHOICES.length);
            Identifier id = Identifier.tryParse(CHOICES[i][1]);
            if (id == null) return;
            SoundEvent ev = BuiltInRegistries.SOUND_EVENT.getValue(id);
            if (ev == null) return;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(ev, Math.max(0.5f, Math.min(2f, pitch)), Math.max(0f, c.sndVol / 100f)));
        } catch (Throwable ignored) {
        }
    }
}
