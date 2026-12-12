package elinarcurios.machine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.world.World;
import net.minecraftforge.fluids.Fluid;

import bwcrossmod.galacticgreg.VoidMinerUtility;
import bwcrossmod.galacticgreg.VoidMinerUtility.DropMap;
import galacticgreg.api.ModDimensionDef;
import galacticgreg.api.enums.DimensionDef;
import gregtech.GTMod;
import gregtech.api.objects.GTUODimension;
import gregtech.api.objects.GTUOFluid;
import gregtech.api.util.GTUtility;

/** Immutable per loaded server dimension. Never store a World reference in an individual profile. */
final class MiningResources {

    private static final Map<World, MiningResources> PROFILES = new IdentityHashMap<>();

    static MiningResources forWorld(World world) {
        return PROFILES.computeIfAbsent(world, MiningResources::new);
    }

    static void unload(World world) {
        PROFILES.remove(world);
    }

    static final class Ore {

        final GTUtility.ItemId id;
        final double share;

        Ore(GTUtility.ItemId id, double share) {
            this.id = id;
            this.share = share;
        }
    }

    static final class Oil {

        final Fluid fluid;
        final int amount;

        Oil(Fluid fluid, int amount) {
            this.fluid = fluid;
            this.amount = amount;
        }
    }

    final Ore[] ores;
    final Oil[] oils;

    private MiningResources(World world) {
        List<Ore> oreList = new ArrayList<>();
        ModDimensionDef def = DimensionDef.getDefForWorld(world);
        if (def != null && def.canBeVoidMined()) {
            String name = def.getDimensionName();
            DropMap base = VoidMinerUtility.dropMapsByDimName.get(name);
            DropMap extra = VoidMinerUtility.extraDropsByDimName.get(name);
            if (base == null) base = new DropMap();
            base.isDistributionCached(extra);
            double total = base.getTotalWeight();
            if (total > 0 && base.getOres() != null) {
                Map<GTUtility.ItemId, Float> weights = base.getInternalMap();
                for (GTUtility.ItemId id : base.getOres()) {
                    Float weight = weights.get(id);
                    if (weight != null && weight > 0) oreList.add(new Ore(id, weight / total));
                }
            }
        }
        // Sort once for the bounded GT/WAILA preview. Production always visits the entire table.
        oreList.sort(
            Comparator.comparingDouble((Ore ore) -> ore.share)
                .reversed());
        ores = oreList.toArray(new Ore[0]);

        Map<Fluid, Integer> amounts = new IdentityHashMap<>();
        GTUODimension dimension = GTMod.proxy.mUndergroundOil.GetDimension(world.provider.dimensionId);
        if (dimension != null) {
            for (GTUOFluid entry : dimension.getFluids()
                .values()) {
                if (entry == null || entry.getFluid() == null || entry.MaxAmount <= 0) continue;
                Fluid fluid = entry.getFluid();
                // Keep the old deterministic seed. Parallelism is applied only when accounting for paid work.
                int amount = entry.getRandomAmount(
                    new Random(
                        fluid.getName()
                            .hashCode()));
                if (amount > 0) amounts.put(fluid, amount);
            }
        }
        List<Oil> oilList = new ArrayList<>();
        amounts.forEach((fluid, amount) -> oilList.add(new Oil(fluid, amount)));
        oilList.sort(
            Comparator.comparingInt((Oil oil) -> oil.amount)
                .reversed()
                .thenComparing(oil -> oil.fluid.getName()));
        oils = oilList.toArray(new Oil[0]);
    }
}
