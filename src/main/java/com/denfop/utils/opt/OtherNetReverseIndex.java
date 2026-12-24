package com.denfop.utils.opt;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Unofficial optimization fork helper: O(degree) reverse index for LocalNet/Cool/Heat/Pressure/Transport networks.
 */
public final class OtherNetReverseIndex<T> {
    private final Map<Object, List<T>> nodeToTicks = new IdentityHashMap<>();
    private final Map<T, List<Object>> tickToNodes = new IdentityHashMap<>();
    private final Map<T, Integer> tickFlags = new IdentityHashMap<>();
    private final Map<BlockPos, Integer> endpointRefCounts = new HashMap<>();
    private final Map<T, List<BlockPos>> tickEndpoints = new IdentityHashMap<>();

    public void beginTick(T tick) {
        unlink(tick);
    }

    public void register(T tick, Object node) {
        if (tick == null || node == null) {
            return;
        }
        nodeToTicks.computeIfAbsent(node, k -> new ArrayList<>(4)).add(tick);
        tickToNodes.computeIfAbsent(tick, k -> new ArrayList<>(8)).add(node);
    }

    public void registerEndpoint(T tick, BlockPos pos) {
        if (tick == null || pos == null) {
            return;
        }
        endpointRefCounts.merge(pos, 1, Integer::sum);
        tickEndpoints.computeIfAbsent(tick, k -> new ArrayList<>(4)).add(pos);
    }

    public boolean hasEndpoint(BlockPos pos) {
        return pos != null && endpointRefCounts.containsKey(pos);
    }

    public boolean hasFlag(T tick, int bit) {
        Integer cur = tickFlags.get(tick);
        return cur != null && (cur & bit) != 0;
    }

    public void setFlag(T tick, int bit) {
        Integer cur = tickFlags.get(tick);
        tickFlags.put(tick, cur == null ? bit : (cur | bit));
    }

    public void unlink(T tick) {
        if (tick == null) {
            return;
        }
        tickFlags.remove(tick);
        List<Object> nodes = tickToNodes.remove(tick);
        if (nodes != null) {
            for (int i = 0, n = nodes.size(); i < n; i++) {
                Object node = nodes.get(i);
                List<T> ticks = nodeToTicks.get(node);
                if (ticks == null) {
                    continue;
                }
                for (int j = ticks.size() - 1; j >= 0; j--) {
                    if (ticks.get(j) == tick) {
                        int last = ticks.size() - 1;
                        if (j != last) {
                            ticks.set(j, ticks.get(last));
                        }
                        ticks.remove(last);
                    }
                }
                if (ticks.isEmpty()) {
                    nodeToTicks.remove(node);
                }
            }
        }
        List<BlockPos> endpoints = tickEndpoints.remove(tick);
        if (endpoints != null) {
            for (int i = 0, n = endpoints.size(); i < n; i++) {
                BlockPos pos = endpoints.get(i);
                Integer cnt = endpointRefCounts.get(pos);
                if (cnt == null || cnt <= 1) {
                    endpointRefCounts.remove(pos);
                } else {
                    endpointRefCounts.put(pos, cnt - 1);
                }
            }
        }
    }

    public List<T> getCopy(Object node) {
        List<T> list = nodeToTicks.get(node);
        if (list == null || list.isEmpty()) {
            return Collections.emptyList();
        }
        return new ArrayList<>(list);
    }

    public void clear() {
        nodeToTicks.clear();
        tickToNodes.clear();
        tickFlags.clear();
        endpointRefCounts.clear();
        tickEndpoints.clear();
    }
}
