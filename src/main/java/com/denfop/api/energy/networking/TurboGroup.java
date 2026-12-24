package com.denfop.api.energy.networking;

import com.denfop.api.energy.interfaces.EnergySink;
import com.denfop.api.energy.interfaces.EnergySource;
import net.minecraft.core.Direction;

final class TurboGroup {
    final EnergySource[] sources;
    final Direction[] srcDirs;
    final EnergySink[] sinks;
    final Direction[] sinkDirs;
    final double[] sinkLosses;
    final ConductorInfo[] conductors;
    final double minBreakdown;

    TurboGroup(
            EnergySource[] sources,
            Direction[] srcDirs,
            EnergySink[] sinks,
            Direction[] sinkDirs,
            double[] sinkLosses,
            ConductorInfo[] conductors,
            double minBreakdown
    ) {
        this.sources = sources;
        this.srcDirs = srcDirs;
        this.sinks = sinks;
        this.sinkDirs = sinkDirs;
        this.sinkLosses = sinkLosses;
        this.conductors = conductors;
        this.minBreakdown = minBreakdown;
    }
}
