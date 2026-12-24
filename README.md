> ## ⚠️ Unofficial Optimization Fork / Неофіційний оптимізаційний форк
>
> **EN:** This is an **unofficial, optimization-only fork** of [ZelGimi/industrialupgrade](https://github.com/ZelGimi/industrialupgrade) (`1.21.1-dev`, **AGPL-3.0**). It is **not** affiliated with or endorsed by the original Industrial Upgrade author(s). It **only** fixes performance bottlenecks and directly related correctness bugs — **no gameplay, content, recipe, or balance changes**.
>
> **UA:** Це **неофіційний форк**, створений **виключно для оптимізації** оригінального [ZelGimi/industrialupgrade](https://github.com/ZelGimi/industrialupgrade) (`1.21.1-dev`, **AGPL-3.0**). Він **не є офіційним** і не пов’язаний з автором оригінального мода. Тут виправлено **лише** проблеми продуктивності та безпосередньо пов’язані баги (без змін геймплею, контенту, рецептів чи балансу).
>
> ### Included Optimizations & Bugfixes (`opt/1.21.1-unofficial`)
> - **`EnergyNetLocal` / `EnergyNetGlobal`:** Lazy 1-BFS component pooling (`O(S+K+C)`), `O(1)` teardown, tier power LUT (`Math.pow`/`Math.log` removed), `ArrayList` chunk index, zero per-tick allocations.
> - **`RecipesCore` + `RecipeIndex` + `InventoryRecipes`:** Multi-slot `Item + DataComponent` recipe index with `continue` fast-fail, `getAmount()` fast-path, `O(N)` `getStacks()` deduplication, loop-based `getOutputFor()`.
> - **`ModUtils`:** Patch-only `areAllDataComponentsEqual` (avoids `PatchedDataComponentMap.keySet()` allocation) and zero-allocation `checkNbtEquality`.
> - **`LocalNet` / `CoolNetLocal` / `HeatNetLocal` / `PressureNetLocal` / `TransportNetLocal`:** `O(degree)` reverse index (`OtherNetReverseIndex`), `O(1)` `hasInSystem()`, `ArrayDeque` traversals, fixes `LocalNet` `IDual` self-assignment (`setPastEnergy1(getPerEnergy1())`), fixes `HeatNetLocal` copy-paste `instanceof ICoolConductor` bug (`IHeatConductor`).
> - **`PollutionManager`:** `O((2r+1)^2)` `collectNearby()`, zero-copy `tick()`, wind-collision pollution merge (fixes ~11.6% pollution loss), depleted `VERY_LOW` chunk pruning.
> - **`IUEventHandler`:** Zero-stream `ItemEntity` scan in `onLevelTick`; static cache cleanup on `ServerStoppedEvent` (`RecipeIndex`, `WorldGenGas.gasMap`, `BlockEntityEarthQuarryController.chunkPos`, `BlockEntityLightningRodController.controllerMap`).
> - **`BlockEntityBase` / `BlockEntityEarthQuarryController`:** `FastUniqueChunkList` (`O(1)` `contains()`).
> - **`BlockEntityMultiMatter`:** Prune empty chunk lists and dimension maps in `onUnloaded()`.

---

![Industrial Upgrade is a comprehensive technology mod that transforms your Minecraft survival experience — from simple tools and early automation to massive factories and complex infrastructure. It greatly increases the challenge and depth of gameplay, extending your survival journey and rewarding careful planning. Perfect for players who enjoy building intricate systems, mastering advanced technologies, and reimagining the legacy of IndustrialCraft² in a fresh, refined form.](https://i.postimg.cc/BvjBhjXS/preview-01.png) ![The mod features its own ore generation system, covering both custom and vanilla ores, arranged in veins. Each vein contains specific ores with defined spawn chances. On a player’s first login, they receive a special tablet — the “Ore Scanner” — which can be used to detect nearby ores.](https://i.postimg.cc/y6mXr4YZ/preview-02.png) ![The mod features three main eras: 
-Primitive 
-Steam 
-Electric 
-Basic](https://i.postimg.cc/RhdtCmNp/preview-03.png) ![ -Improved
-Advanced
-Perfect
-Photonic](https://i.postimg.cc/7Pn0n3m1/preview-04.png) ![The mod also includes a convenient guide that allows you to progress through it from start to finish.](https://i.postimg.cc/J47J6s2f/preview-05.png) ![The mod features a wide variety of energy types:
Coal Industry
Redstone Industry
Oil Industry
-Gasoline
-Diesel](https://i.postimg.cc/XqsZSgzT/preview-06.png) ![Steam Industry
Steam Turbine
Steam Generator
Reactor Industry
Liquid Reactor
Gas Reactor
Graphite Reactor
High-Temperature Reactor
Solar Industry
Assembly Mini Panel
Solar Panel
Wind Industry
Water Industry
Thermal Industry
Gas Power](https://i.postimg.cc/KvYk7dKF/preview-07.png) ![The mod introduces space, but not in the style of the legendary Galacticraft. Instead, it is implemented as an exploration system where you can establish colonies, manage them, and develop their population to extract various ores and liquids.](https://i.postimg.cc/ncws307m/preview-08.png) ![Space map](https://i.postimg.cc/wMDkznp7/preview-09.png) ![Planet information](https://i.postimg.cc/VLcRgsqM/preview-10.png) ![Colony system](https://i.postimg.cc/vZ0tGWpL/preview-11.png) ![The mod adds over 80 different crops that can interact with each other and with bees (from the mod). This allows you to obtain resources by cultivating plants. Crops can be improved through crossbreeding two or more species, or by using genetic technologies to create the perfect variant.](https://i.postimg.cc/3wWCNkhM/preview-12.png) ![Crop and bee](https://i.postimg.cc/2yN40TZm/preview-13.png) ![The mod adds 5 types of bees, each tied to specific biomes. Their mechanics differ greatly from vanilla. Bees are now divided into 4 types: gatherer, builder, healer, and defender — each performing its own unique role. Over time, they can mutate and also accelerate crop growth.
With prolonged crop growth acceleration, bees can produce additional loot besides honey and royal jelly.](https://i.postimg.cc/9f4ZVsPC/preview-14.png) ![The mod offers a wide variety of armor — from basic to energy-powered (nano-spectral). You can also fly using a jetpack and charge your items via an energy backpack. Additionally, armor can be used to protect against volcanic gases and radioactivity.](https://i.postimg.cc/DZLG4sYN/preview-15.png) ![Credits,License
Source Code: AGPLv3
Textures & Assets: CC BY-NC-ND 
Required & Core Add-ons
Power Utilities — energy conversion
Simply Quarry — automated quarries
Quantum Generators — generates quantum energy
You are free to use this mod in modpacks.
It is recommended to share your feedback about the mod on GitHub or Discord.
Please also report bugs, crashes, and dupes on GitHub or Discord.
The mod positions itself as the spiritual successor of IC2 and may only resemble it in basic mechanics common to all tech mods.
The mod author is not part of the IC2 Dev team and has no affiliation with them.](https://i.postimg.cc/L6HPhJky/preview-16.png)
