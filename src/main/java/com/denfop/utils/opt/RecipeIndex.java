package com.denfop.utils.opt;

import com.denfop.api.recipe.BaseMachineRecipe;
import com.denfop.recipe.IInputItemStack;
import com.denfop.utils.ModUtils;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Unofficial optimization fork helper: thread-safe, exact-parity multi-slot Item + DataComponent recipe index.
 */
public final class RecipeIndex {

    private static final class OrderedRecipe {
        final int order;
        final BaseMachineRecipe recipe;

        OrderedRecipe(int order, BaseMachineRecipe recipe) {
            this.order = order;
            this.recipe = recipe;
        }
    }

    private static final class ItemBucket {
        final List<OrderedRecipe> all;
        final List<BaseMachineRecipe> allRaw;
        final DataComponentType<?> splitType;
        final Map<Object, List<OrderedRecipe>> byComponent;
        final Map<Object, List<BaseMachineRecipe>> byComponentRaw;
        final List<OrderedRecipe> withoutComponent;

        ItemBucket(List<OrderedRecipe> all, List<BaseMachineRecipe> allRaw,
                   DataComponentType<?> splitType,
                   Map<Object, List<OrderedRecipe>> byComponent,
                   Map<Object, List<BaseMachineRecipe>> byComponentRaw,
                   List<OrderedRecipe> withoutComponent) {
            this.all = all;
            this.allRaw = allRaw;
            this.splitType = splitType;
            this.byComponent = byComponent;
            this.byComponentRaw = byComponentRaw;
            this.withoutComponent = withoutComponent;
        }

        int estimate(ItemStack stack) {
            if (this.splitType == null) {
                return this.allRaw.size();
            }
            if (!stack.has(this.splitType)) {
                return this.withoutComponent.size();
            }
            Object val = stack.get(this.splitType);
            if (this.byComponentRaw != null) {
                List<BaseMachineRecipe> sub = this.byComponentRaw.get(val);
                return sub != null ? sub.size() : 0;
            }
            List<OrderedRecipe> sub = this.byComponent.get(val);
            return (sub != null ? sub.size() : 0) + this.withoutComponent.size();
        }

        List<BaseMachineRecipe> resolve(ItemStack stack) {
            if (this.splitType == null) {
                return this.allRaw;
            }
            if (!stack.has(this.splitType)) {
                if (this.withoutComponent.isEmpty()) {
                    return Collections.emptyList();
                }
                List<BaseMachineRecipe> out = new ArrayList<>(this.withoutComponent.size());
                for (int i = 0, n = this.withoutComponent.size(); i < n; i++) {
                    out.add(this.withoutComponent.get(i).recipe);
                }
                return out;
            }
            Object val = stack.get(this.splitType);
            if (this.byComponentRaw != null) {
                List<BaseMachineRecipe> subRaw = this.byComponentRaw.get(val);
                return subRaw != null ? subRaw : Collections.emptyList();
            }
            List<OrderedRecipe> sub = this.byComponent.get(val);
            if (sub == null || sub.isEmpty()) {
                if (this.withoutComponent.isEmpty()) {
                    return Collections.emptyList();
                }
                List<BaseMachineRecipe> out = new ArrayList<>(this.withoutComponent.size());
                for (int i = 0, n = this.withoutComponent.size(); i < n; i++) {
                    out.add(this.withoutComponent.get(i).recipe);
                }
                return out;
            }
            int sn = sub.size();
            int wn = this.withoutComponent.size();
            List<BaseMachineRecipe> merged = new ArrayList<>(sn + wn);
            int si = 0;
            int wi = 0;
            while (si < sn && wi < wn) {
                OrderedRecipe a = sub.get(si);
                OrderedRecipe b = this.withoutComponent.get(wi);
                if (a.order <= b.order) {
                    merged.add(a.recipe);
                    si++;
                } else {
                    merged.add(b.recipe);
                    wi++;
                }
            }
            while (si < sn) {
                merged.add(sub.get(si++).recipe);
            }
            while (wi < wn) {
                merged.add(this.withoutComponent.get(wi++).recipe);
            }
            return merged;
        }
    }

    private static final class Entry {
        final int size;
        final BaseMachineRecipe first;
        final BaseMachineRecipe last;
        final boolean required;
        final boolean hasWildcard;
        final Map<Item, ItemBucket> byItemAnySlot;
        final List<Map<Item, ItemBucket>> bySlot;

        Entry(int size, BaseMachineRecipe first, BaseMachineRecipe last, boolean required,
              boolean hasWildcard, Map<Item, ItemBucket> byItemAnySlot,
              List<Map<Item, ItemBucket>> bySlot) {
            this.size = size;
            this.first = first;
            this.last = last;
            this.required = required;
            this.hasWildcard = hasWildcard;
            this.byItemAnySlot = byItemAnySlot;
            this.bySlot = bySlot;
        }
    }

    private static final Map<List<BaseMachineRecipe>, Entry> CACHE = new IdentityHashMap<>();
    private static final int SUB_INDEX_THRESHOLD = 16;

    private RecipeIndex() {
    }

    public static List<BaseMachineRecipe> candidates(
            List<BaseMachineRecipe> recipes,
            boolean required,
            List<ItemStack> stacks,
            int activeSlots
    ) {
        if (recipes == null || recipes.isEmpty() || stacks == null || stacks.isEmpty()) {
            return recipes != null ? recipes : Collections.emptyList();
        }
        int sz = recipes.size();
        if (sz <= 8) {
            return recipes;
        }
        int slotLimit = Math.min(activeSlots, stacks.size());
        if (slotLimit <= 0) {
            return recipes;
        }

        BaseMachineRecipe first = recipes.get(0);
        BaseMachineRecipe last = recipes.get(sz - 1);

        Entry entry;
        synchronized (CACHE) {
            entry = CACHE.get(recipes);
            if (entry == null || entry.size != sz || entry.first != first || entry.last != last || entry.required != required) {
                entry = build(recipes, sz, first, last, required);
                CACHE.put(recipes, entry);
            }
        }
        if (entry.hasWildcard) {
            return recipes;
        }

        ItemBucket bestBucket = null;
        ItemStack bestStack = null;
        int bestEstimate = Integer.MAX_VALUE;

        for (int s = 0; s < slotLimit; s++) {
            ItemStack st = stacks.get(s);
            if (st == null || st.isEmpty()) {
                continue;
            }
            Map<Item, ItemBucket> map;
            if (required) {
                if (s >= entry.bySlot.size()) {
                    continue;
                }
                map = entry.bySlot.get(s);
            } else {
                map = entry.byItemAnySlot;
            }
            ItemBucket bucket = map.get(st.getItem());
            if (bucket == null) {
                return Collections.emptyList();
            }
            int est = bucket.estimate(st);
            if (est == 0) {
                return Collections.emptyList();
            }
            if (est < bestEstimate) {
                bestEstimate = est;
                bestBucket = bucket;
                bestStack = st;
            }
        }

        if (bestBucket == null) {
            return recipes;
        }
        return bestBucket.resolve(bestStack);
    }

    public static void clear() {
        synchronized (CACHE) {
            CACHE.clear();
        }
    }

    private static Entry build(
            List<BaseMachineRecipe> recipes,
            int sz,
            BaseMachineRecipe first,
            BaseMachineRecipe last,
            boolean required
    ) {
        if (required) {
            List<Map<Item, List<OrderedRecipe>>> rawSlots = new ArrayList<>();
            boolean hasWildcard = false;
            for (int ri = 0; ri < sz; ri++) {
                BaseMachineRecipe rec = recipes.get(ri);
                if (rec == null || rec.input == null || rec.input.getInputs() == null || rec.input.getInputs().isEmpty()) {
                    hasWildcard = true;
                    break;
                }
                List<IInputItemStack> inputs = rec.input.getInputs();
                OrderedRecipe ord = new OrderedRecipe(ri, rec);
                for (int si = 0, sn = inputs.size(); si < sn; si++) {
                    IInputItemStack in = inputs.get(si);
                    if (in == null) {
                        hasWildcard = true;
                        break;
                    }
                    List<ItemStack> variants = in.getInputs();
                    if (variants == null || variants.isEmpty()) {
                        hasWildcard = true;
                        break;
                    }
                    while (rawSlots.size() <= si) {
                        rawSlots.add(new IdentityHashMap<>());
                    }
                    Map<Item, List<OrderedRecipe>> slotMap = rawSlots.get(si);
                    IdentityHashMap<Item, Boolean> seen = new IdentityHashMap<>(4);
                    for (int vi = 0, vn = variants.size(); vi < vn; vi++) {
                        ItemStack vs = variants.get(vi);
                        if (vs == null || vs.isEmpty()) {
                            hasWildcard = true;
                            break;
                        }
                        Item item = vs.getItem();
                        if (seen.put(item, Boolean.TRUE) != null) {
                            continue;
                        }
                        slotMap.computeIfAbsent(item, k -> new ArrayList<>(4)).add(ord);
                    }
                    if (hasWildcard) {
                        break;
                    }
                }
                if (hasWildcard) {
                    break;
                }
            }
            if (hasWildcard) {
                return new Entry(sz, first, last, true, true, null, Collections.emptyList());
            }
            List<Map<Item, ItemBucket>> finalSlots = new ArrayList<>(rawSlots.size());
            for (int si = 0; si < rawSlots.size(); si++) {
                Map<Item, List<OrderedRecipe>> rawMap = rawSlots.get(si);
                Map<Item, ItemBucket> builtMap = new IdentityHashMap<>(rawMap.size() * 2);
                for (Map.Entry<Item, List<OrderedRecipe>> e : rawMap.entrySet()) {
                    builtMap.put(e.getKey(), buildBucket(e.getKey(), e.getValue(), si));
                }
                finalSlots.add(builtMap);
            }
            return new Entry(sz, first, last, true, false, null, finalSlots);
        }

        Map<Item, List<OrderedRecipe>> rawAny = new IdentityHashMap<>();
        boolean hasWildcard = false;
        for (int ri = 0; ri < sz; ri++) {
            BaseMachineRecipe rec = recipes.get(ri);
            if (rec == null || rec.input == null || rec.input.getInputs() == null || rec.input.getInputs().isEmpty()) {
                hasWildcard = true;
                break;
            }
            List<IInputItemStack> inputs = rec.input.getInputs();
            OrderedRecipe ord = new OrderedRecipe(ri, rec);
            IdentityHashMap<Item, Boolean> seenInRecipe = new IdentityHashMap<>(8);
            boolean recipeHasAnyItem = false;
            for (int si = 0, sn = inputs.size(); si < sn; si++) {
                IInputItemStack in = inputs.get(si);
                if (in == null) {
                    hasWildcard = true;
                    break;
                }
                List<ItemStack> variants = in.getInputs();
                if (variants == null || variants.isEmpty()) {
                    hasWildcard = true;
                    break;
                }
                for (int vi = 0, vn = variants.size(); vi < vn; vi++) {
                    ItemStack vs = variants.get(vi);
                    if (vs == null || vs.isEmpty()) {
                        hasWildcard = true;
                        break;
                    }
                    Item item = vs.getItem();
                    recipeHasAnyItem = true;
                    if (seenInRecipe.put(item, Boolean.TRUE) != null) {
                        continue;
                    }
                    rawAny.computeIfAbsent(item, k -> new ArrayList<>(4)).add(ord);
                }
                if (hasWildcard) {
                    break;
                }
            }
            if (hasWildcard || !recipeHasAnyItem) {
                hasWildcard = true;
                break;
            }
        }
        if (hasWildcard) {
            return new Entry(sz, first, last, false, true, Collections.emptyMap(), Collections.emptyList());
        }
        Map<Item, ItemBucket> builtAny = new IdentityHashMap<>(rawAny.size() * 2);
        for (Map.Entry<Item, List<OrderedRecipe>> e : rawAny.entrySet()) {
            builtAny.put(e.getKey(), buildBucket(e.getKey(), e.getValue(), -1));
        }
        return new Entry(sz, first, last, false, false, builtAny, Collections.emptyList());
    }

    private static ItemBucket buildBucket(Item item, List<OrderedRecipe> list, int fixedSlot) {
        int n = list.size();
        List<BaseMachineRecipe> raw = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            raw.add(list.get(i).recipe);
        }
        if (n <= SUB_INDEX_THRESHOLD) {
            return new ItemBucket(list, raw, null, null, null, Collections.emptyList());
        }

        ItemStack[] matchedStacks = new ItemStack[n];
        IdentityHashMap<DataComponentType<?>, Map<Object, Integer>> cardinality = new IdentityHashMap<>();
        int candidatesWithPatch = 0;

        for (int i = 0; i < n; i++) {
            ItemStack unique = findUniqueVariantForItem(list.get(i).recipe, item, fixedSlot);
            matchedStacks[i] = unique;
            if (unique == null) {
                continue;
            }
            DataComponentPatch patch = unique.getComponentsPatch();
            if (patch.isEmpty()) {
                continue;
            }
            boolean counted = false;
            for (Map.Entry<DataComponentType<?>, Optional<?>> e : patch.entrySet()) {
                DataComponentType<?> type = e.getKey();
                Optional<?> opt = e.getValue();
                if (opt.isEmpty() || ModUtils.ignoredNbtKeys.contains(type)) {
                    continue;
                }
                Object val = opt.get();
                cardinality.computeIfAbsent(type, k -> new HashMap<>()).merge(val, 1, Integer::sum);
                counted = true;
            }
            if (counted) {
                candidatesWithPatch++;
            }
        }

        if (candidatesWithPatch < 4 || cardinality.isEmpty()) {
            return new ItemBucket(list, raw, null, null, null, Collections.emptyList());
        }

        DataComponentType<?> bestType = null;
        int bestScore = 0;
        for (Map.Entry<DataComponentType<?>, Map<Object, Integer>> e : cardinality.entrySet()) {
            Map<Object, Integer> vals = e.getValue();
            if (vals.size() < 2) {
                continue;
            }
            int covered = 0;
            for (Integer cnt : vals.values()) {
                covered += cnt;
            }
            int score = covered * Math.min(vals.size(), 256);
            if (score > bestScore) {
                bestScore = score;
                bestType = e.getKey();
            }
        }

        if (bestType == null) {
            return new ItemBucket(list, raw, null, null, null, Collections.emptyList());
        }

        Map<Object, List<OrderedRecipe>> byComp = new HashMap<>();
        List<OrderedRecipe> without = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            OrderedRecipe ord = list.get(i);
            ItemStack unique = matchedStacks[i];
            if (unique == null || !unique.has(bestType)) {
                without.add(ord);
                continue;
            }
            Object val = unique.get(bestType);
            byComp.computeIfAbsent(val, k -> new ArrayList<>(4)).add(ord);
        }

        if (byComp.size() < 2 || without.size() >= n - 2) {
            return new ItemBucket(list, raw, null, null, null, Collections.emptyList());
        }
        Map<Object, List<BaseMachineRecipe>> byCompRaw = null;
        if (without.isEmpty()) {
            byCompRaw = new HashMap<>(byComp.size() * 2);
            for (Map.Entry<Object, List<OrderedRecipe>> e : byComp.entrySet()) {
                List<OrderedRecipe> ol = e.getValue();
                List<BaseMachineRecipe> rl = new ArrayList<>(ol.size());
                for (int i = 0, on = ol.size(); i < on; i++) {
                    rl.add(ol.get(i).recipe);
                }
                byCompRaw.put(e.getKey(), rl);
            }
        }
        return new ItemBucket(list, raw, bestType, byComp, byCompRaw, without);
    }

    private static ItemStack findUniqueVariantForItem(BaseMachineRecipe rec, Item item, int fixedSlot) {
        List<IInputItemStack> inputs = rec.input.getInputs();
        if (fixedSlot >= 0) {
            if (fixedSlot >= inputs.size()) {
                return null;
            }
            List<ItemStack> vars = inputs.get(fixedSlot).getInputs();
            if (vars.size() != 1) {
                return null;
            }
            ItemStack vs = vars.get(0);
            return (vs != null && !vs.isEmpty() && vs.getItem() == item) ? vs : null;
        }
        ItemStack found = null;
        for (int si = 0, sn = inputs.size(); si < sn; si++) {
            List<ItemStack> vars = inputs.get(si).getInputs();
            boolean slotMatchesItem = false;
            for (int vi = 0, vn = vars.size(); vi < vn; vi++) {
                ItemStack vs = vars.get(vi);
                if (vs != null && !vs.isEmpty() && vs.getItem() == item) {
                    slotMatchesItem = true;
                    break;
                }
            }
            if (!slotMatchesItem) {
                continue;
            }
            if (found != null || vars.size() != 1) {
                return null;
            }
            found = vars.get(0);
        }
        return found;
    }
}
