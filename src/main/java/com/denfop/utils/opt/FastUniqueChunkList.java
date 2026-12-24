package com.denfop.utils.opt;

import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.HashSet;

/**
 * Unofficial optimization fork helper: ArrayList + HashSet for O(1) contains() and O(1) amortized add().
 */
public final class FastUniqueChunkList extends ArrayList<ChunkPos> {
    private final HashSet<ChunkPos> set = new HashSet<>(64);

    @Override
    public boolean contains(Object o) {
        return set.contains(o);
    }

    @Override
    public boolean add(ChunkPos pos) {
        if (set.add(pos)) {
            return super.add(pos);
        }
        return false;
    }

    @Override
    public boolean remove(Object o) {
        if (set.remove(o)) {
            return super.remove(o);
        }
        return false;
    }

    @Override
    public void clear() {
        set.clear();
        super.clear();
    }
}
