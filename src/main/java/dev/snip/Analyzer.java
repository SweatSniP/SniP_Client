package dev.snip;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Looks at one loaded chunk and returns a scored Hit, or null if nothing interesting is in it. */
public interface Analyzer {
    Finder.Hit analyze(ClientLevel level, ChunkAccess chunk, int cx, int cz);
}
