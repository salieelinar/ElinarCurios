package elinarcurios.mixin;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import elinarcurios.client.WaypointHud;
import elinarcurios.client.WaypointWorldPicker;

@Mixin(Minecraft.class)
public abstract class MixinMinecraftHoneycombEscape {

    // Only the in-world Escape shortcut in runTick. Focus-loss pause has a separate caller.
    @Redirect(
        method = "runTick",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;displayInGameMenu()V"))
    private void elinarcurios$handleEscape(Minecraft client) {
        if (!WaypointWorldPicker.INSTANCE.cancelBinding(client) && !WaypointHud.dismissOnEscape())
            client.displayInGameMenu();
    }
}
