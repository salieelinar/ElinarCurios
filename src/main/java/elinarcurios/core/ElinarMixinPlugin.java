package elinarcurios.core;

import java.util.List;
import java.util.Set;

import net.minecraft.launchwrapper.Launch;

import org.spongepowered.asm.lib.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Probe mod resources without loading target classes before their transformers run. */
public final class ElinarMixinPlugin implements IMixinConfigPlugin {

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.endsWith("Goggles") || targetClassName.startsWith("thaumcraft.")
            || mixinClassName.endsWith(".MixinWailaNodeAspects")) {
            if (!hasClass("thaumcraft.common.Thaumcraft")) return false;
        }
        if (targetClassName.startsWith("forestry.") || targetClassName.startsWith("galaxyspace.")
            || targetClassName.startsWith("micdoodle8.mods.galacticraft.")
            || targetClassName.startsWith("yalter.mousetweaks.")
            || targetClassName.startsWith("com.brandon3055.")
            || targetClassName.startsWith("mcp.mobius.")
            || targetClassName.startsWith("thaumcraft.")) return hasClass(targetClassName);
        return true;
    }

    private static boolean hasClass(String name) {
        return Launch.classLoader.getResource(name.replace('.', '/') + ".class") != null;
    }

    @Override
    public void onLoad(String mixinPackage) {}

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetName, ClassNode node, String mixin, IMixinInfo info) {}

    @Override
    public void postApply(String targetName, ClassNode node, String mixin, IMixinInfo info) {}
}
