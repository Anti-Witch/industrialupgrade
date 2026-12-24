package com.denfop.api.energy.networking;

import com.denfop.api.energy.interfaces.EnergySink;
import net.minecraft.core.Direction;

final class TurboSinkEntry {
    final EnergySink sink;
    final Direction dir;
    final double loss;
    final int tier;

    TurboSinkEntry(EnergySink sink, Direction dir, double loss, int tier) {
        this.sink = sink;
        this.dir = dir;
        this.loss = loss;
        this.tier = tier;
    }
}
