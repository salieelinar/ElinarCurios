package elinarcurios.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import elinarcurios.inventory.ContainerMultiPage;

/** Prevent Mouse Tweaks from also sending vanilla window clicks for our empty-cursor Shift sweep. */
@Pseudo
@Mixin(targets = "yalter.mousetweaks.handlers.ClickHandler", remap = false)
public abstract class MixinMouseTweaksClickHandler {

    @Inject(method = "handleLMBTweak", at = @At("HEAD"), cancellable = true, require = 0)
    private void elinarcurios$quickDeposit(CallbackInfo ci) {
        final Minecraft mc = Minecraft.getMinecraft();
        if (mc.currentScreen instanceof GuiContainer
            && ((GuiContainer) mc.currentScreen).inventorySlots instanceof ContainerMultiPage
            && GuiScreen.isShiftKeyDown()
            && mc.thePlayer.inventory.getItemStack() == null) ci.cancel();
    }
}
