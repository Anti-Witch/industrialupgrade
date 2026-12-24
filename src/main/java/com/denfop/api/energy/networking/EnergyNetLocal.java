package com.denfop.api.energy.networking;

import com.denfop.api.energy.EnergyTick;
import com.denfop.api.energy.EnergyTickList;
import com.denfop.api.energy.InfoCable;
import com.denfop.api.energy.event.unload.EnergyTileUnLoadEvent;
import com.denfop.api.energy.interfaces.*;
import com.denfop.api.energy.utils.SunCoef;
import com.denfop.api.otherenergies.common.InfoTile;
import com.denfop.api.otherenergies.transport.ITransportTile;
import com.denfop.api.otherenergies.transport.TransportNetGlobal;
import com.denfop.api.otherenergies.transport.event.TransportTileUnLoadEvent;
import com.denfop.blockentity.base.BlockEntityBase;
import com.denfop.network.packet.PacketExplosion;
import com.denfop.world.WorldBaseGen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Tuple;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.common.NeoForge;

import java.util.*;

public class EnergyNetLocal {


    public static EnergyNetLocal EMPTY = new EnergyNetLocal();
    final EnergyTickList<EnergyTick> energyTickList = new EnergyTickList<>();
    final List<EnergySource> sourceToUpdateList = new LinkedList<>();
    private final List<EnergyController> controllerList;
    private final Map<BlockPos, EnergyTile> chunkCoordinatesIEnergyTileMap;
    private final Map<ChunkPos, List<EnergySink>> chunkPosListMap = new HashMap<>();
    private final List<EnergySource> energySourceList = new ArrayList<>();
    private final List<EnergyConductor> conductorsRemove = new LinkedList<>();
    private final boolean hasrestrictions;
    private final boolean explosing;
    private final boolean ignoring;
    private final boolean losing;
    private final List<TurboGroup> optGroups = new ArrayList<>();
    private final IdentityHashMap<EnergySource, EnergyTick> optSourceToTick = new IdentityHashMap<>();
    private boolean optDirty = true;
    private long optStamp = 1_000_000L;
    List<EnergySink> explodeTiles = new ArrayList<>();
    private Level world;
    private SunCoef suncoef;
    private int tick;

    EnergyNetLocal(final Level world) {
        this.world = world;
        this.controllerList = new ArrayList<>();
        this.chunkCoordinatesIEnergyTileMap = new HashMap<>();
        this.tick = 0;
        this.suncoef = new SunCoef(world);
        this.losing = EnergyNetGlobal.instance.getLosing();
        this.ignoring = EnergyNetGlobal.instance.needIgnoringTiers();
        this.explosing = EnergyNetGlobal.instance.needExplosion();
        this.hasrestrictions = EnergyNetGlobal.instance.hasRestrictions();
    }

    EnergyNetLocal() {
        this.world = null;
        this.controllerList = new ArrayList<>();
        this.chunkCoordinatesIEnergyTileMap = new HashMap<>();
        this.tick = 0;
        this.suncoef = null;
        this.losing = EnergyNetGlobal.instance.getLosing();
        this.ignoring = EnergyNetGlobal.instance.needIgnoringTiers();
        this.explosing = EnergyNetGlobal.instance.needExplosion();
        this.hasrestrictions = EnergyNetGlobal.instance.hasRestrictions();
    }

    public void setWorld(final Level world) {
        this.world = world;
    }

    public void explodeTiles(EnergySink sink) {

        if (!(sink instanceof EnergySource)) {
            explodeMachineAt(getTileFromIEnergy(sink));
            removeTile(sink);
        } else {
            energySourceList.add((EnergySource) sink);
        }

    }

    void explodeMachineAt(BlockEntity entity) {
        if (entity == null)
            return;
        if (this.explosing) {
            final BlockPos pos = entity.getBlockPos();
            final ITransportTile transportTile = TransportNetGlobal.instance.getSubTile(world, pos);
            if (transportTile != null) {
                NeoForge.EVENT_BUS.post(new TransportTileUnLoadEvent(
                        world,
                        transportTile
                ));
            }
            if (!(entity instanceof BlockEntityBase)) {
                EnergyTile energyTile = EnergyNetGlobal.instance.getTile(world, pos);
                if (energyTile != null) {
                    NeoForge.EVENT_BUS.post(new EnergyTileUnLoadEvent(
                            world,
                            energyTile
                    ));
                }
            }
            Explosion explosion = new Explosion(this.world, null, pos.getX(), pos.getY() + 1, pos.getZ(), 4, false, Explosion.BlockInteraction.KEEP);
            this.world.playSound(
                    null,
                    pos.getX(),
                    pos.getY(),
                    pos.getZ(),
                    SoundEvents.GENERIC_EXPLODE,
                    SoundSource.BLOCKS,
                    4.0F,
                    (1.0F + (this.world.random.nextFloat() - this.world.random.nextFloat()) * 0.2F) * 0.7F
            );

            world.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            new PacketExplosion(explosion, 4, false, false);

        }
    }

    public SunCoef getSuncoef() {
        if (suncoef == null) {
            suncoef = new SunCoef(world);
        }
        return suncoef;
    }

    public void addController(EnergyController tile1) {
        this.controllerList.add(tile1);
    }

    public void removeController(EnergyController tile1) {
        this.controllerList.remove(tile1);
        tile1.unload();
    }

    public void addTile(EnergyTile tile1) {

        try {
            this.addTileEntity(tile1.getPos(), tile1);
        } catch (Exception ignored) {

        }


    }

    public void addTile(EnergyTile tile, BlockEntity tileentity) {

        try {
            this.addTileEntity(tileentity.getBlockPos(), tile);
        } catch (Exception ignored) {

        }


    }

    public BlockPos getPos(final EnergyTile tile) {
        return tile.getPos();
    }

    public Map<ChunkPos, List<EnergySink>> getChunkPosListMap() {
        return chunkPosListMap;
    }

    public void addTileEntity(final BlockPos coords, final EnergyTile tile) {
        if (this.chunkCoordinatesIEnergyTileMap.containsKey(coords)) {
            return;
        }
        this.chunkCoordinatesIEnergyTileMap.put(coords, tile);
        this.updateAdd(coords, tile);
        if (tile instanceof EnergySink sink) {
            ChunkPos cp = new ChunkPos(coords);
            List<EnergySink> list = this.chunkPosListMap.get(cp);
            if (list == null) {
                list = new ArrayList<>(4);
                this.chunkPosListMap.put(cp, list);
            }
            list.add(sink);
        }
        if (tile instanceof EnergySource src) {
            if (!this.optSourceToTick.containsKey(src)) {
                EnergyTick et = new EnergyTick(src, null);
                this.optSourceToTick.put(src, et);
                this.energyTickList.add(et);
            }
        }
        this.optDirty = true;
    }

    private void updateAdd(BlockPos pos, EnergyTile tile) {
        for (final Direction dir : Direction.values()) {
            BlockPos pos1 = pos
                    .offset(dir.getNormal());
            final EnergyTile tile1 = this.chunkCoordinatesIEnergyTileMap.get(pos1);
            if (tile1 != EnergyNetGlobal.EMPTY && tile1 != null) {
                final Direction inverseDirection2 = dir.getOpposite();
                if (tile instanceof Dual) {
                    tile1.AddTile(tile, inverseDirection2);
                    tile.AddTile(tile1, dir);
                } else if (tile1 instanceof EnergyEmitter && tile instanceof EnergyAcceptor) {
                    final EnergyEmitter sender2 = (EnergyEmitter) tile1;
                    final EnergyAcceptor receiver2 = (EnergyAcceptor) tile;
                    if (tile1 instanceof Dual) {
                        tile1.AddTile(tile, inverseDirection2);
                        tile.AddTile(tile1, dir);
                    } else if (sender2.emitsEnergyTo(receiver2, dir.getOpposite()) && receiver2.acceptsEnergyFrom(
                            sender2,
                            inverseDirection2.getOpposite()
                    )) {
                        tile1.AddTile(tile, dir.getOpposite());
                        tile.AddTile(tile1, dir);
                    }
                } else if (tile1 instanceof EnergyAcceptor && tile instanceof EnergyEmitter) {
                    final EnergyEmitter sender2 = (EnergyEmitter) tile;
                    final EnergyAcceptor receiver2 = (EnergyAcceptor) tile1;
                    if (tile1 instanceof Dual) {
                        tile1.AddTile(tile, inverseDirection2);
                        tile.AddTile(tile1, dir);
                    } else if (sender2.emitsEnergyTo(receiver2, dir) && receiver2.acceptsEnergyFrom(
                            sender2,
                            inverseDirection2
                    )) {
                        tile1.AddTile(tile, dir.getOpposite());
                        tile.AddTile(tile1, dir);
                    }
                }
            }

        }
    }


    public void removeTile(EnergyTile tile1) {
        if (tile1 != EnergyNetGlobal.EMPTY) {
            this.removeTileEntity(tile1);
        }

    }


    public void removeTileEntity(EnergyTile tile) {
        BlockPos coord = tile.getPos();
        if (coord == null || !this.chunkCoordinatesIEnergyTileMap.containsKey(coord)) {
            return;
        }
        this.chunkCoordinatesIEnergyTileMap.remove(coord);
        if (tile instanceof EnergySink sink) {
            ChunkPos cp = new ChunkPos(coord);
            List<EnergySink> list = this.chunkPosListMap.get(cp);
            if (list != null) {
                list.remove(sink);
                if (list.isEmpty()) {
                    this.chunkPosListMap.remove(cp);
                }
            }
        }
        if (tile instanceof EnergySource src) {
            EnergyTick removed = this.optSourceToTick.remove(src);
            if (removed != null) {
                this.energyTickList.remove(removed);
            }
        }
        this.updateRemove(coord, tile);
        this.optDirty = true;
    }

    private void updateRemove(BlockPos pos, EnergyTile tile) {
        for (final Direction dir : Direction.values()) {
            BlockPos pos1 = pos
                    .offset(dir.getNormal());
            final EnergyTile tile1 = this.chunkCoordinatesIEnergyTileMap.get(pos1);
            if (tile1 != EnergyNetGlobal.EMPTY && tile1 != null) {
                tile1.RemoveTile(tile, dir.getOpposite());
            }

        }
    }


    public double emitEnergyFrom(final EnergySource energySource, double amount, final EnergyTick tick) {
        List<Path> energyPaths = tick.getList();
        if (energyPaths == null) {
            final Tuple<List<Path>, LinkedList<Integer>> triple = this.discover(
                    energySource,
                    tick
            );
            energyPaths = triple.getA();
            List<Integer> conductors = tick.getConductors();
            if (conductors == null) {
                tick.setConductors(triple.getB());
            } else {
                tick.setConductors(triple.getB());
            }


            tick.setList(energyPaths);
            tick.rework();
            if (!this.controllerList.isEmpty()) {
                this.controllerList.forEach(EnergyController::work);
            }
        }


        if (amount > 0) {
            for (Path energyPath : energyPaths) {
                if (energySource.canExtractEnergy(energyPath.sourceDirection) <= 0) {
                    continue;
                }
                final EnergySink energySink = energyPath.target;
                double demandedEnergy = energySink.getDemandedEnergy(energyPath.targetDirection);
                if (demandedEnergy <= 0.0) {
                    continue;
                }
                double energyProvided = energySource.canExtractEnergy(energyPath.sourceDirection);

                double adding;
                if (this.hasrestrictions && !this.explosing) {
                    adding = Math.min(energyProvided, Math.min(demandedEnergy, energyPath.min) + energyPath.loss);
                } else if (this.hasrestrictions) {
                    adding = Math.min(energyProvided, demandedEnergy + energyPath.loss);
                } else {
                    adding = Math.min(energyProvided, demandedEnergy + energyPath.loss);
                }
                adding -= energyPath.loss;
                if (energyPath.isLimit) {
                    adding = Math.min(adding, energyPath.limit_amount);
                }
                if (adding <= 0.0D) {
                    continue;
                }
                if (this.ignoring) {

                    int tier = energySink.getSinkTier(energyPath.targetDirection);
                    if (!(energySink instanceof MultiDual)) {
                        int tier1 = EnergyNetGlobal.instance.getTierFromPower(adding);
                        if (tier1 > tier) {
                            if (energyPath.hasController) {
                                continue;
                            }
                            explodeTiles.add(energySink);
                            continue;
                        }
                    } else {
                        int tier1 = energySource.getSourceTier(energyPath.sourceDirection);
                        if (tier1 > tier) {
                            if (energyPath.hasController) {
                                continue;
                            }
                            explodeTiles.add(energySink);
                            continue;
                        }
                    }
                }
                energySink.receiveEnergy(energyPath.targetDirection, adding);
                energyPath.adding = adding;
                energyPath.tick(this.tick, adding);
                energySource.extractEnergy(energyPath.sourceDirection, adding);
                tick.addEnergy(adding);
                amount -= adding;
                amount -= energyPath.loss;
                amount = Math.max(0, amount);
                for (ConductorInfo energyConductor : energyPath.getConductorList()) {
                    energyConductor.addEnergy((byte) this.tick, adding);
                    if (this.hasrestrictions && this.explosing) {
                        if (adding > energyPath.min) {
                            if (energyConductor.getBreakdownEnergy() < adding) {
                                conductorsRemove.add((EnergyConductor) this.getTileEntity(energyConductor.getPos()));
                            } else {
                                break;
                            }
                        }
                    }
                }

            }
        }

        return amount;
    }

    public double getTotalEnergyEmitted(final EnergyTile tileEntity) {
        double ret = 0.0;
        int col = 0;
        if (tileEntity instanceof EnergyConductor) {
            ret = Math.max(((EnergyConductor) tileEntity).getInfo().getEnergy(this.tick), ret);
            return ret;
        }

        if ((tileEntity instanceof EnergySource)) {
            EnergySource advEnergySource = (EnergySource) tileEntity;
            if (!(advEnergySource instanceof Dual) && advEnergySource.isSource()) {
                ret = Math.max(0, advEnergySource.getPerEnergy() - advEnergySource.getPastEnergy());
            } else if ((advEnergySource instanceof Dual) && advEnergySource.isSource()) {
                Dual dual = (Dual) advEnergySource;
                ret = Math.max(0, dual.getPerEnergy1() - dual.getPastEnergy1());

            }
        }

        return ret;
    }

    public double getTotalEnergySunken(final EnergyTile tileEntity) {
        double ret = 0.0;
        int col = 0;
        if (!(tileEntity instanceof EnergySink)) {
            if (tileEntity instanceof EnergyConductor) {
                if (tileEntity instanceof EnergyConductor) {
                    ret = Math.max(((EnergyConductor) tileEntity).getInfo().getEnergy(this.tick), ret);
                    return ret;
                }
            }
        } else {
            EnergySink advEnergySink = (EnergySink) tileEntity;
            if (advEnergySink.isSink()) {
                if (this.tick - 1 == advEnergySink.getTick()
                        || this.tick == advEnergySink.getTick()
                        || this.tick + 1 == advEnergySink.getTick()
                ) {
                    ret = Math.max(0, advEnergySink.getPerEnergy() - advEnergySink.getPastEnergy());
                }

            }

        }
        return ret;
    }

    public BlockEntity getTileFromIEnergy(EnergyTile tile) {
        if (tile instanceof BlockEntity) {
            return (BlockEntity) tile;
        }


        return world.getBlockEntity(tile.getPos());
    }

    public Tuple<List<Path>, LinkedList<Integer>> discover(
            final EnergySource emitter,
            final EnergyTick tick
    ) {
        final LinkedList<EnergyTile> tileEntitiesToCheck = new LinkedList<>();
        List<Path> energyPaths = new LinkedList<>();
        long id = WorldBaseGen.random.nextLong();
        emitter.setId(id);
        tileEntitiesToCheck.push(emitter);
        LinkedList<Integer> set = new LinkedList<>();
        while (!tileEntitiesToCheck.isEmpty()) {
            final EnergyTile currentTileEntity = tileEntitiesToCheck.pop();
            final List<InfoTile<EnergyTile>> validReceivers = this.getValidReceivers(currentTileEntity);
            InfoCable cable = null;
            if (currentTileEntity instanceof EnergyConductor) {
                cable = ((EnergyConductor) currentTileEntity).getCable();
            }
            for (final InfoTile<EnergyTile> validReceiver : validReceivers) {
                if (validReceiver.tileEntity != emitter && validReceiver.tileEntity.getIdNetwork() != id) {
                    validReceiver.tileEntity.setId(id);
                    if (validReceiver.tileEntity instanceof EnergySink) {
                        energyPaths.add(new Path((EnergySink) validReceiver.tileEntity, validReceiver.direction));
                        continue;
                    }

                    if (validReceiver.tileEntity instanceof EnergyConductor) {
                        EnergyConductor conductor = (EnergyConductor) validReceiver.tileEntity;
                        conductor.setCable(new InfoCable(conductor, validReceiver.direction, cable));
                        tileEntitiesToCheck.push(validReceiver.tileEntity);

                    }
                }
            }
        }
        int id1 = WorldBaseGen.random.nextInt();
        energyPaths = new ArrayList<>(energyPaths);

        for (Path energyPath : energyPaths) {
            EnergyTile tileEntity = energyPath.target;
            List<ConductorInfo> pathConductorsList = new LinkedList<>();
            energyPath.target.getEnergyTickList().add(tick.getSource().hashCode());
            Direction energyBlockLink = energyPath.targetDirection;
            energyPath.sourceDirection = null;
            Direction direction = null;
            tileEntity = tileEntity.getTiles().get(energyBlockLink);
            if (!(tileEntity instanceof EnergyConductor)) {
                continue;
            }
            InfoCable prev;
            InfoCable cable = ((EnergyConductor) tileEntity).getCable();
            while (cable != null) {

                final EnergyConductor energyConductor = cable.getConductor();
                pathConductorsList.add(energyConductor.getInfo());
                if (energyConductor.getHashCodeSource() != id1) {
                    energyConductor.setHashCodeSource(id1);
                    set.add(energyConductor.hashCode());
                }
                if (energyConductor.getConductorBreakdownEnergy() - 1 < energyPath.getMin()) {
                    energyPath.setMin(energyConductor.getConductorBreakdownEnergy() - 1);
                }
                if (this.losing) {
                    energyPath.loss += energyConductor.getConductionLoss();
                }

                prev = cable;
                cable = cable.getPrev();

                if (cable == null) {
                    direction = prev.getConductor().getTiles().entrySet().stream()
                            .filter(entry -> entry.getValue() == emitter)
                            .map(Map.Entry::getKey)
                            .findFirst()
                            .orElse(null);
                    break;
                }
            }
            if (direction != null)
                energyPath.sourceDirection = direction.getOpposite();
            energyPath.conductorList = new ArrayList<>(pathConductorsList);

        }
        return new Tuple<>(energyPaths, set);
    }

    public List<InfoTile<EnergyTile>> getValidReceivers(final EnergyTile emitter) {

        final BlockPos tile1;
        tile1 = emitter.getPos();
        if (tile1 != null) {
            if (emitter instanceof Dual) {
                final List<InfoTile<EnergyTile>> validReceivers = new LinkedList<>();
                for (InfoTile<EnergyTile> entry : emitter.getValidReceivers()) {
                    EnergyTile target2;
                    target2 = entry.tileEntity;
                    if (target2 == emitter) {
                        continue;
                    }
                    if (target2 != EnergyNetGlobal.EMPTY) {
                        final Direction inverseDirection2 = entry.direction;
                        if (target2 instanceof EnergyAcceptor) {
                            final EnergyEmitter sender2 = (EnergyEmitter) emitter;
                            final EnergyAcceptor receiver2 = (EnergyAcceptor) target2;
                            if (sender2.emitsEnergyTo(receiver2, inverseDirection2.getOpposite()) && receiver2.acceptsEnergyFrom(
                                    sender2,
                                    inverseDirection2
                            )) {
                                validReceivers.add(entry);
                            }
                        } else {
                            validReceivers.add(entry);
                        }
                    }
                }
                return validReceivers;
            } else {
                final List<InfoTile<EnergyTile>> validReceivers = new LinkedList<>();
                for (InfoTile<EnergyTile> entry : emitter.getValidReceivers()) {
                    EnergyTile target2;
                    target2 = entry.tileEntity;
                    if (target2 == emitter) {
                        continue;
                    }
                    if (target2 != EnergyNetGlobal.EMPTY) {
                        final Direction inverseDirection2 = entry.direction;
                        if (target2 instanceof EnergyAcceptor && !(target2 instanceof EnergyConductor && emitter instanceof EnergyConductor)) {
                            final EnergyEmitter sender2 = (EnergyEmitter) emitter;
                            final EnergyAcceptor receiver2 = (EnergyAcceptor) target2;
                            if (sender2.emitsEnergyTo(receiver2, inverseDirection2.getOpposite()) && receiver2.acceptsEnergyFrom(
                                    sender2,
                                    inverseDirection2
                            )) {
                                validReceivers.add(entry);
                            }
                        } else {
                            validReceivers.add(entry);
                        }
                    }
                }
                return validReceivers;
            }

        }


        return Collections.emptyList();
    }


    public void remove1(final EnergySource par1) {
        this.optDirty = true;
    }

    public void remove(final EnergySource par1) {
        EnergyTick removed = this.optSourceToTick.remove(par1);
        if (removed != null) {
            this.energyTickList.remove(removed);
        }
        this.optDirty = true;
    }

    public void removeAll(final List<EnergyTick> par1) {
        if (par1 != null && !par1.isEmpty()) {
            this.optDirty = true;
        }
    }


    public List<Path> getPaths(final EnergyAcceptor par1) {
        final List<Path> paths = new ArrayList<>();
        if (par1 instanceof EnergyConductor) {
            for (EnergyTick tick : energyTickList) {
                final List<Path> paths1 = tick.getList();
                if (paths1 != null) {
                    for (Path path : paths1) {
                        if (path.getConductorList().contains(((EnergyConductor) par1).getInfo())) {
                            paths.add(path);
                            break;
                        }
                    }

                }
            }
            return paths;
        }
        List<EnergyTick> sources_list = this.getSources(par1);
        if (sources_list == null || sources_list.isEmpty()) {
            return paths;
        }
        for (final EnergyTick source : sources_list) {
            paths.addAll(source.getList());
        }
        return paths;
    }

    public List<EnergyTick> getSources(final EnergyAcceptor par1) {
        return Collections.emptyList();
    }

    public void clear() {
        this.energyTickList.clear();
        this.optSourceToTick.clear();
        this.optGroups.clear();
        this.optDirty = true;
    }


    public List<InfoTile<EnergyTile>> getValidReceiversSubstitute(final EnergyTile emitter) {
        final BlockPos tile1;
        tile1 = emitter.getPos();
        if (tile1 != null) {
            if (emitter instanceof Dual) {
                final List<InfoTile<EnergyTile>> validReceivers = new LinkedList<>();
                for (InfoTile<EnergyTile> entry : emitter.getValidReceivers()) {
                    EnergyTile target2;
                    target2 = entry.tileEntity;
                    if (target2 == emitter) {
                        continue;
                    }
                    if (target2 != EnergyNetGlobal.EMPTY) {
                        final Direction inverseDirection2 = entry.direction;
                        if (target2 instanceof EnergyAcceptor) {
                            final EnergyEmitter sender2 = (EnergyEmitter) emitter;
                            final EnergyAcceptor receiver2 = (EnergyAcceptor) target2;
                            if (sender2.emitsEnergyTo(receiver2, inverseDirection2.getOpposite()) && receiver2.acceptsEnergyFrom(
                                    sender2,
                                    inverseDirection2
                            )) {
                                validReceivers.add(entry);
                            }
                        } else {
                            validReceivers.add(entry);
                        }
                    }
                }
                return validReceivers;
            } else {
                return emitter.getValidReceivers();
            }

        }


        return Collections.emptyList();
    }


    private void optRebuildGroups() {
        this.optGroups.clear();
        this.optDirty = false;

        int srcCount = this.energyTickList.size();
        if (srcCount == 0) {
            return;
        }

        long componentStamp = ++this.optStamp;
        IdentityHashMap<EnergyTile, Long> visitedSrc = new IdentityHashMap<>(srcCount * 2);
        ArrayDeque<EnergyTile> queue = new ArrayDeque<>(128);
        IdentityHashMap<EnergyTile, Double> hopLoss = new IdentityHashMap<>(256);

        for (int i = 0; i < srcCount; i++) {
            EnergyTick et = this.energyTickList.get(i);
            EnergySource seed = et.getSource();
            if (seed == null || seed.isRemovedTile() || visitedSrc.containsKey(seed)) {
                continue;
            }

            long localStamp = ++this.optStamp;
            List<EnergySource> gSources = new ArrayList<>();
            List<Direction> gSrcDirs = new ArrayList<>();
            IdentityHashMap<EnergySink, TurboSinkEntry> gSinksMap = new IdentityHashMap<>();
            List<ConductorInfo> gConds = new ArrayList<>();
            IdentityHashMap<EnergyConductor, Boolean> seenConds = new IdentityHashMap<>();
            double minBreakdown = Double.MAX_VALUE;

            queue.clear();
            hopLoss.clear();
            visitedSrc.put(seed, componentStamp);
            seed.setId(localStamp);
            hopLoss.put(seed, 0.0);
            queue.add(seed);

            gSources.add(seed);
            gSrcDirs.add(optPickFirstDir(seed));

            while (!queue.isEmpty()) {
                EnergyTile cur = queue.poll();
                double curLoss = hopLoss.getOrDefault(cur, 0.0);
                List<InfoTile<EnergyTile>> neighbors = cur.getValidReceivers();
                if (neighbors == null || neighbors.isEmpty()) {
                    continue;
                }
                for (int ni = 0, nLen = neighbors.size(); ni < nLen; ni++) {
                    InfoTile<EnergyTile> info = neighbors.get(ni);
                    EnergyTile nxt = info.tileEntity;
                    if (nxt == null || nxt == EnergyNetGlobal.EMPTY || nxt == cur || nxt.isRemovedTile()) {
                        continue;
                    }
                    Direction intoNxt = info.direction;
                    if (nxt instanceof EnergyConductor cond) {
                        if (seenConds.put(cond, Boolean.TRUE) == null) {
                            gConds.add(cond.getInfo());
                            double brk = cond.getConductorBreakdownEnergy();
                            if (brk < minBreakdown) {
                                minBreakdown = brk;
                            }
                            hopLoss.put(cond, this.losing ? (curLoss + cond.getConductionLoss()) : 0.0);
                            nxt.setId(localStamp);
                            queue.add(cond);
                        }
                    } else {
                        if (nxt instanceof EnergySink sink) {
                            boolean allowed = true;
                            if (cur instanceof EnergyEmitter em && sink instanceof EnergyAcceptor acc && !(cur instanceof EnergyConductor && sink instanceof EnergyConductor)) {
                                allowed = em.emitsEnergyTo(acc, intoNxt.getOpposite()) && acc.acceptsEnergyFrom(em, intoNxt);
                            }
                            if (allowed && !gSinksMap.containsKey(sink)) {
                                gSinksMap.put(sink, new TurboSinkEntry(sink, intoNxt, curLoss, sink.getSinkTier(intoNxt)));
                            }
                        }
                        if (nxt instanceof EnergySource src && !visitedSrc.containsKey(src)) {
                            visitedSrc.put(src, componentStamp);
                            gSources.add(src);
                            gSrcDirs.add(intoNxt);
                            hopLoss.put(src, 0.0);
                            if (src instanceof Dual) {
                                queue.add(src);
                            }
                        }
                    }
                }
            }

            if (!gSinksMap.isEmpty()) {
                List<TurboSinkEntry> sortedSinks = new ArrayList<>(gSinksMap.values());
                sortedSinks.sort(Comparator.comparingInt(e -> e.tier));
                int kLen = sortedSinks.size();
                EnergySink[] sinksArr = new EnergySink[kLen];
                Direction[] sinkDirsArr = new Direction[kLen];
                double[] sinkLossesArr = new double[kLen];
                for (int k = 0; k < kLen; k++) {
                    TurboSinkEntry se = sortedSinks.get(k);
                    sinksArr[k] = se.sink;
                    sinkDirsArr[k] = se.dir;
                    sinkLossesArr[k] = se.loss;
                }
                this.optGroups.add(new TurboGroup(
                        gSources.toArray(new EnergySource[0]),
                        gSrcDirs.toArray(new Direction[0]),
                        sinksArr,
                        sinkDirsArr,
                        sinkLossesArr,
                        gConds.toArray(new ConductorInfo[0]),
                        minBreakdown
                ));
            }
        }

        if (!this.controllerList.isEmpty()) {
            for (int i = 0, n = this.controllerList.size(); i < n; i++) {
                this.controllerList.get(i).work();
            }
        }
    }

    private static Direction optPickFirstDir(EnergyTile tile) {
        Map<Direction, EnergyTile> map = tile.getTiles();
        if (map != null && !map.isEmpty()) {
            for (Direction d : map.keySet()) {
                if (d != null) return d;
            }
        }
        return Direction.DOWN;
    }

    public void onTickEnd() {
        if (!this.energySourceList.isEmpty()) {
            for (int i = 0, n = this.energySourceList.size(); i < n; i++) {
                EnergySource source = this.energySourceList.get(i);
                this.removeTile(source);
                this.explodeMachineAt(this.getTileFromIEnergy(source));
            }
            this.energySourceList.clear();
        }
        if (!this.conductorsRemove.isEmpty()) {
            for (int i = 0, n = this.conductorsRemove.size(); i < n; i++) {
                EnergyConductor conductor = this.conductorsRemove.get(i);
                if (conductor instanceof BlockEntityBase tile) {
                    tile.onUnloaded();
                }
                this.world.removeBlock(conductor.getPos(), false);
            }
            this.conductorsRemove.clear();
        }
        if (this.suncoef == null) {
            this.suncoef = new SunCoef(this.world);
        }
        this.suncoef.calculate();

        if (!this.sourceToUpdateList.isEmpty()) {
            this.sourceToUpdateList.clear();
            this.optDirty = true;
        }
        if (this.optDirty) {
            this.optRebuildGroups();
        }

        final int curTick = this.tick;
        final byte curTickByte = (byte) curTick;
        final boolean doLoss = this.losing;
        final boolean doRestr = this.hasrestrictions;
        final boolean doExpl = this.explosing;
        final boolean doIgn = this.ignoring;

        for (int gi = 0, gLen = this.optGroups.size(); gi < gLen; gi++) {
            TurboGroup g = this.optGroups.get(gi);
            EnergySource[] sources = g.sources;
            Direction[] srcDirs = g.srcDirs;
            EnergySink[] sinks = g.sinks;
            Direction[] sinkDirs = g.sinkDirs;
            double[] sinkLosses = g.sinkLosses;
            int sinkCount = sinks.length;
            int sinkCursor = 0;
            double groupDelivered = 0.0;
            double maxAdding = 0.0;
            double minLimit = g.minBreakdown - 1.0;

            for (int si = 0; si < sources.length; si++) {
                EnergySource src = sources[si];
                if (src.isRemovedTile()) {
                    this.optDirty = true;
                    continue;
                }
                boolean isDual = src instanceof Dual;
                if (src.isSource()) {
                    if (!isDual) {
                        src.setPastEnergy(src.getPerEnergy());
                    } else {
                        ((Dual) src).setPastEnergy1(((Dual) src).getPerEnergy1());
                    }
                }
                if (sinkCursor >= sinkCount) {
                    continue;
                }
                Direction sDir = srcDirs[si];
                int multi = (src instanceof MultiDual) ? 4 : 1;
                double maxPower = EnergyNetGlobal.instance.getPowerFromTier(src.getSourceTier(sDir));

                for (int k = 0; k < multi && sinkCursor < sinkCount; k++) {
                    double offer = Math.min(src.canExtractEnergy(sDir), maxPower);
                    if (offer <= 0.0) {
                        break;
                    }
                    while (sinkCursor < sinkCount) {
                        double provided = src.canExtractEnergy(sDir);
                        if (provided <= 0.0) {
                            break;
                        }
                        EnergySink sink = sinks[sinkCursor];
                        if (sink == src) {
                            sinkCursor++;
                            continue;
                        }
                        if (sink.isRemovedTile()) {
                            this.optDirty = true;
                            sinkCursor++;
                            continue;
                        }
                        Direction tDir = sinkDirs[sinkCursor];
                        double demanded = sink.getDemandedEnergy(tDir);
                        if (demanded <= 0.0) {
                            sinkCursor++;
                            continue;
                        }
                        double loss = doLoss ? sinkLosses[sinkCursor] : 0.0;
                        double adding = (doRestr && !doExpl)
                                ? Math.min(provided, Math.min(demanded, minLimit) + loss)
                                : Math.min(provided, demanded + loss);
                        adding -= loss;
                        if (adding <= 0.0) {
                            break;
                        }
                        if (doIgn) {
                            int sinkTier = sink.getSinkTier(tDir);
                            int sentTier = (sink instanceof MultiDual)
                                    ? src.getSourceTier(sDir)
                                    : EnergyNetGlobal.instance.getTierFromPower(adding);
                            if (sentTier > sinkTier) {
                                this.explodeTiles.add(sink);
                                sinkCursor++;
                                continue;
                            }
                        }

                        sink.receiveEnergy(tDir, adding);
                        if (sink.isSink()) {
                            if (sink.getTick() != curTick) {
                                sink.addTick(curTick);
                                sink.setPastEnergy(sink.getPerEnergy());
                            }
                            sink.addPerEnergy(adding);
                        }
                        src.extractEnergy(sDir, adding);
                        if (src.isSource()) {
                            if (!isDual) {
                                src.addPerEnergy(adding);
                            } else {
                                ((Dual) src).addPerEnergy1(adding);
                            }
                        }
                        groupDelivered += adding;
                        if (adding > maxAdding) {
                            maxAdding = adding;
                        }
                        if (sink.getDemandedEnergy(tDir) <= 0.0) {
                            sinkCursor++;
                        }
                        if (src.canExtractEnergy(sDir) <= 0.0) {
                            break;
                        }
                    }
                }
            }

            if (groupDelivered > 0.0) {
                ConductorInfo[] conds = g.conductors;
                boolean checkOverload = doRestr && doExpl && maxAdding > minLimit;
                for (int ci = 0; ci < conds.length; ci++) {
                    ConductorInfo info = conds[ci];
                    info.addEnergy(curTickByte, groupDelivered);
                    if (checkOverload && info.getBreakdownEnergy() < maxAdding) {
                        EnergyTile ct = this.chunkCoordinatesIEnergyTileMap.get(info.getPos());
                        if (ct instanceof EnergyConductor ec) {
                            this.conductorsRemove.add(ec);
                        }
                    }
                }
            }
        }

        if (!this.explodeTiles.isEmpty()) {
            for (int i = 0, n = this.explodeTiles.size(); i < n; i++) {
                this.explodeTiles(this.explodeTiles.get(i));
            }
            this.explodeTiles.clear();
        }
        this.tick++;
        if (this.tick > 100) {
            this.tick = 0;
        }
    }

    public EnergyTile getTileEntity(BlockPos pos) {
        return this.chunkCoordinatesIEnergyTileMap.getOrDefault(pos, EnergyNetGlobal.EMPTY);
    }

    public NodeStats getNodeStats(final EnergyTile tile) {

        final double emitted = this.getTotalEnergyEmitted(tile);
        final double received = this.getTotalEnergySunken(tile);
        return new NodeStats(received, emitted);

    }

    public List<Path> getEnergyPaths(EnergyTile energyTile) {
        List<Path> energyPathList = new ArrayList<>();
        if (energyTile instanceof EnergySource) {
            return energyPathList;
        }
        if (energyTile instanceof EnergyConductor) {
            return this.getPaths((EnergyAcceptor) energyTile);
        }
        return energyPathList;
    }


    public Map<BlockPos, EnergyTile> getChunkCoordinatesIEnergyTileMap() {
        return chunkCoordinatesIEnergyTileMap;
    }


    public void onUnload() {
        this.energyTickList.clear();
        this.optSourceToTick.clear();
        this.optGroups.clear();
        this.chunkCoordinatesIEnergyTileMap.clear();
        this.chunkPosListMap.clear();
        this.controllerList.clear();
        this.suncoef = null;
        this.optDirty = false;
    }

    public void onTileEntityAdded(final EnergyAcceptor tile) {
        this.optDirty = true;
    }

    private void removeTile(BlockPos coord) {
        final EnergyTile tile = this.chunkCoordinatesIEnergyTileMap.remove(coord);
        if (tile != null) {
            this.updateRemove(coord, tile);
        }
    }

    public void onTileEntityRemoved(final EnergyAcceptor par1) {

        this.onTileEntityAdded(par1);
    }


}
