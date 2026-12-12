package elinarcurios.player;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import elinarcurios.util.WandPoolConstants;
import thaumcraft.api.aspects.Aspect;

/** Standalone regression check. Run on the mod's development classpath with Thaumcraft. */
public final class WandPoolCheck {

    private static final Random RANDOM = new Random(42);

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void expand(Map<String, Long> expected, Aspect aspect, long amount) {
        if (aspect.isPrimal()) {
            expected.merge(aspect.getTag(), amount, Long::sum);
        } else {
            for (Aspect component : aspect.getComponents()) expand(expected, component, amount);
        }
    }

    public static void main(String[] args) throws Exception {
        Field store = WandPoolStorage.class.getDeclaredField("data");
        store.setAccessible(true);
        store.set(null, new WandPoolData());
        Aspect compound = Aspect.LIGHT;
        for (long raw : new long[] { 1, 37, 99, 100, 101, 237 }) {
            UUID id = UUID.randomUUID();
            WandPool.setForOwner(id, compound, raw);
            WandPoolTickHandler.decompose(id, RANDOM);
            check(WandPool.getForOwner(id, compound) == Math.max(0, raw - 100), "wrong debit at " + raw);
            for (Aspect component : compound.getComponents()) {
                check(WandPool.getForOwner(id, component) == Math.min(raw, 100), "wrong credit at " + raw);
            }
        }

        UUID owner = UUID.randomUUID();
        Map<String, Long> expected = new HashMap<>();
        for (Aspect aspect : Aspect.aspects.values()) {
            long amount = 1 + RANDOM.nextInt(250);
            WandPool.setForOwner(owner, aspect, amount);
            expand(expected, aspect, amount);
        }
        int steps = 0;
        while (WandPool.poolFor(owner).size() > 6 && steps++ < 10000) {
            WandPoolTickHandler.decompose(owner, RANDOM);
        }
        WandPoolTickHandler.decompose(owner, RANDOM);
        check(expected.size() == 6 && expected.equals(WandPool.poolFor(owner)), "compound residue or wrong total");
        Aspect full = compound.getComponents()[0];
        WandPool.setForOwner(owner, full, WandPoolConstants.CAPACITY - 1);
        WandPool.setForOwner(owner, compound, 37);
        WandPoolTickHandler.decompose(owner, RANDOM);
        check(WandPool.getForOwner(owner, full) == WandPoolConstants.CAPACITY, "capacity clamp");
        check(!WandPool.poolFor(owner).containsKey(compound.getTag()), "zero balance retained");
        System.out.println("OK: " + Aspect.aspects.size() + " aspects -> 6 primals in " + steps + " steps. " + expected);
    }
}
