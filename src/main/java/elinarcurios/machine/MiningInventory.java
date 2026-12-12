package elinarcurios.machine;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

import gregtech.api.util.GTUtility;

/** Per-controller stock and fractions. NBT uses resource identities, independent of the shared table's order. */
final class MiningInventory {

    final MinerStock<GTUtility.ItemId> items = new MinerStock<>();
    final MinerStock<Fluid> fluids = new MinerStock<>();
    private final Map<GTUtility.ItemId, Double> oreCredit = new HashMap<>();
    private final Map<Fluid, Long> fluidCredit = new HashMap<>();

    void produce(MiningResources resources, MinerProgress progress) {
        double total = (double) MTEComprehensiveMiningPlant.ORE_PER_SECOND_PER_PARALLEL * progress.oreTicks
            / MinerProgress.SECOND;
        for (MiningResources.Ore ore : resources.ores) {
            double credit = oreCredit.getOrDefault(ore.id, 0.0) + total * ore.share;
            long whole = (long) credit;
            oreCredit.put(ore.id, credit - whole);
            if (whole > 0) items.stock.merge(ore.id, whole, Long::sum);
        }
        if (progress.fluidTicks == 0) return;
        for (MiningResources.Oil oil : resources.oils) {
            // Even Integer.MAX_VALUE * 2000 * 86400 * 20 fits in a long.
            long units = fluidCredit.getOrDefault(oil.fluid, 0L) + oil.amount * progress.fluidTicks;
            long whole = units / MinerProgress.FLUID_DIVISOR;
            fluidCredit.put(oil.fluid, units % MinerProgress.FLUID_DIVISOR);
            if (whole > 0) fluids.stock.merge(oil.fluid, whole, Long::sum);
        }
    }

    /** GT can query drops before breakBlock, or only simulate them. Never mutate or export live stock here. */
    MiningInventory forDrop(MiningResources resources, MinerProgress progress) {
        MiningInventory copy = new MiningInventory();
        copy.items.stock.putAll(items.stock);
        copy.fluids.stock.putAll(fluids.stock);
        copy.oreCredit.putAll(oreCredit);
        copy.fluidCredit.putAll(fluidCredit);
        if (progress.ticks > 0) copy.produce(resources, progress);
        return copy;
    }

    boolean hasRequests() {
        return !items.requests.isEmpty() || !fluids.requests.isEmpty();
    }

    boolean hasStock() {
        return !items.stock.isEmpty() || !fluids.stock.isEmpty();
    }

    boolean hasContents() {
        return hasStock() || oreCredit.values()
            .stream()
            .anyMatch(value -> value > 0)
            || fluidCredit.values()
                .stream()
                .anyMatch(value -> value > 0);
    }

    private static <K> void writeAmounts(NBTTagCompound tag, MinerStock<K> buffer, K key) {
        tag.setLong("n", buffer.stock.get(key));
        Long due = buffer.requests.get(key);
        if (due != null) tag.setLong("due", due);
    }

    private static <K> void readAmounts(NBTTagCompound tag, MinerStock<K> buffer, K key) {
        long n = tag.getLong("n");
        if (n <= 0) return;
        buffer.stock.put(key, n);
        long due = Math.min(n, tag.getLong("due"));
        if (due > 0) buffer.requests.put(key, due);
    }

    void write(NBTTagCompound nbt) {
        NBTTagList ores = new NBTTagList();
        items.stock.keySet()
            .forEach(id -> {
                NBTTagCompound tag = new NBTTagCompound();
                tag.setTag("id", id.writeToNBT());
                writeAmounts(tag, items, id);
                ores.appendTag(tag);
            });
        nbt.setTag("items", ores);

        NBTTagList oils = new NBTTagList();
        fluids.stock.keySet()
            .forEach(fluid -> {
                NBTTagCompound tag = new NBTTagCompound();
                tag.setString("fluid", fluid.getName());
                writeAmounts(tag, fluids, fluid);
                oils.appendTag(tag);
            });
        nbt.setTag("cacheFluids", oils);

        NBTTagList fractions = new NBTTagList();
        oreCredit.forEach((id, fraction) -> {
            if (fraction <= 0) return;
            NBTTagCompound tag = id.writeToNBT();
            tag.setDouble("fraction", fraction);
            fractions.appendTag(tag);
        });
        nbt.setTag("oreCredit", fractions);

        NBTTagCompound remainder = new NBTTagCompound();
        fluidCredit.forEach((fluid, units) -> { if (units > 0) remainder.setLong(fluid.getName(), units); });
        nbt.setTag("fluidCredit", remainder);
    }

    void read(NBTTagCompound nbt) {
        items.clear();
        fluids.clear();
        oreCredit.clear();
        fluidCredit.clear();
        NBTTagList ores = nbt.getTagList("items", 10);
        for (int i = 0; i < ores.tagCount(); i++) {
            NBTTagCompound tag = ores.getCompoundTagAt(i);
            GTUtility.ItemId id = GTUtility.ItemId.create(tag.getCompoundTag("id"));
            if (id != null) readAmounts(tag, items, id);
        }
        NBTTagList oils = nbt.getTagList("cacheFluids", 10);
        for (int i = 0; i < oils.tagCount(); i++) {
            NBTTagCompound tag = oils.getCompoundTagAt(i);
            Fluid fluid = FluidRegistry.getFluid(tag.getString("fluid"));
            if (fluid != null) readAmounts(tag, fluids, fluid);
        }
        NBTTagList fractions = nbt.getTagList("oreCredit", 10);
        for (int i = 0; i < fractions.tagCount(); i++) {
            NBTTagCompound tag = fractions.getCompoundTagAt(i);
            double fraction = tag.getDouble("fraction");
            if (fraction > 0 && fraction < 1) oreCredit.put(GTUtility.ItemId.create(tag), fraction);
        }
        NBTTagCompound remainder = nbt.getCompoundTag("fluidCredit");
        for (Object key : remainder.func_150296_c()) {
            Fluid fluid = FluidRegistry.getFluid((String) key);
            long units = remainder.getLong((String) key);
            if (fluid != null && units > 0 && units < MinerProgress.FLUID_DIVISOR) fluidCredit.put(fluid, units);
        }
    }
}
