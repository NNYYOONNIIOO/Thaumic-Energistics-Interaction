package com.tei.mixin;

import appeng.api.storage.data.IAEItemStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiContainer;
import appeng.client.gui.implementations.GuiMEMonitorable;
import appeng.client.me.SlotME;
import com.tei.integration.EssentiaIntegrationContext;
import com.tei.integration.EssentiaPacketType;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.GuiScreenEvent;
import nyonio.terminal_interaction_integration.client.TerminalInteractionHandler;
import nyonio.terminal_interaction_integration.api.IPacketType;
import org.lwjgl.input.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import thaumcraft.api.aspects.Aspect;
import thaumcraft.api.aspects.AspectList;
import thaumcraft.api.aspects.IEssentiaContainerItem;
import thaumicenergistics.api.storage.IAEEssentiaStack;
import thaumicenergistics.item.ItemDummyAspect;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Supplies TII's own mouse handler with the selected Aspect before it creates
 * its native interaction packet. TII remains responsible for the click,
 * tooltip, packet, and server-side interaction itself.
 */
@Mixin(value = TerminalInteractionHandler.class, remap = false)
public abstract class MixinTiiTerminalInteractionHandler {
    @Shadow
    private Slot getSlotUnderMouse(GuiContainer gui) {
        throw new AssertionError();
    }

    @Inject(method = "onMouseInput", at = @At("HEAD"), require = 0)
    private void tei$captureSelectedAspect(
            GuiScreenEvent.MouseInputEvent.Pre event, CallbackInfo callback) {
        if (Mouse.getEventButton() != 1 || !Mouse.getEventButtonState()) {
            return;
        }
        GuiScreen screen = event.getGui();
        if (!(screen instanceof GuiMEMonitorable)
                || !(screen instanceof GuiContainer)) {
            return;
        }

        Slot slot = getSlotUnderMouse((GuiContainer) screen);
        if (!(slot instanceof SlotME)) {
            return;
        }
        IAEItemStack aeStack = ((SlotME) slot).getAEStack();
        if (aeStack == null) {
            return;
        }
        if (!IAEEssentiaStack.class.isInstance(aeStack)
                && !(aeStack.getItem() instanceof ItemDummyAspect)) {
            return;
        }
        Aspect aspect = com.tei.util.EssentiaAspectResolver.getAspect(aeStack);
        if (aspect == null) {
            return;
        }
        ItemStack representation = aeStack.asItemStackRepresentation();
        if (!representation.isEmpty() && representation.getItem() instanceof ItemDummyAspect
                && EssentiaPacketType.INSTANCE.isPacket(representation)) {
            EssentiaIntegrationContext.setResource(representation);
        }
        EssentiaIntegrationContext.setAspect(aspect);
    }

    /**
     * IPacketType has no stack argument and the TII provider therefore uses a
     * thread-local Aspect while building its tooltip. Reset it for every draw
     * so a previous hover cannot leak into the current fill/extract label.
     */
    @Inject(method = "onDrawScreenPost", at = @At("HEAD"), require = 0)
    private void tei$refreshDisplayAspect(
            GuiScreenEvent.DrawScreenEvent.Post event, CallbackInfo callback) {
        EssentiaIntegrationContext.clear();
        if (!(event.getGui() instanceof GuiMEMonitorable)) {
            return;
        }

        Aspect held = tei$getHeldAspect();
        if (held != null) {
            EssentiaIntegrationContext.setAspect(held);
            return;
        }

        Aspect hovered = tei$getHoveredAspect();
        if (hovered != null) {
            EssentiaIntegrationContext.setAspect(hovered);
        }
    }

    /**
     * TII uses one packet type for every Aspect, so its native fill tooltip
     * does not know which Aspect is in the held container. Replace only the
     * final fill line, leaving TII in charge of the interaction and AE2 in
     * charge of the stack amount rendering.
     */
    @ModifyArg(
            method = "onDrawScreenPost",
            at = @At(value = "INVOKE",
                    target = "Lappeng/client/gui/implementations/GuiMEMonitorable;drawHoveringText(Ljava/util/List;II)V"),
            index = 0,
            require = 0)
    private List<String> tei$resolveEssentiaTooltipForMeGrid(List<String> text) {
        return tei$resolveEssentiaTooltipLines(text);
    }

    /** Fallback for mappings where the inherited draw method is the call owner. */
    @ModifyArg(
            method = "onDrawScreenPost",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiScreen;drawHoveringText(Ljava/util/List;II)V"),
            index = 0,
            require = 0)
    private List<String> tei$resolveEssentiaTooltipForGuiScreen(List<String> text) {
        return tei$resolveEssentiaTooltipLines(text);
    }

    /**
     * TII computes the final resource name from IPacketType without passing
     * the hovered stack to the provider. Resolve that call at the last point
     * before the tooltip is built, so a filled held container always names its
     * own Aspect instead of the virtual stack under the cursor.
     */
    @Redirect(
            method = "onDrawScreenPost",
            at = @At(value = "INVOKE",
                    target = "Lnyonio/terminal_interaction_integration/api/IPacketType;getDisplayName()Ljava/lang/String;"),
            require = 0)
    private String tei$resolveEssentiaDisplayName(IPacketType packetType) {
        if (packetType == EssentiaPacketType.INSTANCE) {
            Aspect held = tei$getHeldAspect();
            if (held != null) {
                return held.getName();
            }

            Aspect hovered = tei$getHoveredAspect();
            if (hovered != null) {
                return hovered.getName();
            }
        }
        return packetType.getDisplayName();
    }

    private List<String> tei$resolveEssentiaTooltipLines(List<String> text) {
        if (text == null || text.isEmpty()) {
            return text;
        }

        // Filling puts essentia into the held container, so its label must
        // use the held container's Aspect. Extraction removes the resource
        // under the mouse, so that label uses the hovered Aspect.
        Aspect held = tei$getHeldAspect();
        Aspect hovered = tei$getHoveredAspect();
        List<String> resolved = new ArrayList<>(text.size());
        for (String line : text) {
            if (tei$isFillActionLine(line) && held != null) {
                resolved.add(tei$resolveFillLine(line, held.getName()));
            } else if (tei$isExtractActionLine(line) && hovered != null) {
                resolved.add(tei$resolveFillLine(line, hovered.getName()));
            } else {
                resolved.add(line);
            }
        }
        return resolved;
    }

    private String tei$resolveFillLine(String line, String displayName) {
        if (line == null || !tei$isFillLine(line)) {
            return line;
        }

        int separator = Math.max(line.lastIndexOf(' '), line.lastIndexOf('\u3000'));
        if (separator >= 0 && separator + 1 < line.length()) {
            return line.substring(0, separator + 1) + displayName;
        }
        return line;
    }

    private boolean tei$isFillLine(String line) {
        return tei$isFillActionLine(line) || tei$isExtractActionLine(line);
    }

    private boolean tei$isFillActionLine(String line) {
        if (line == null) {
            return false;
        }
        String lower = line.toLowerCase(Locale.ROOT);
        return line.contains("填充") || lower.contains("fill");
    }

    private boolean tei$isExtractActionLine(String line) {
        if (line == null) {
            return false;
        }
        String lower = line.toLowerCase(Locale.ROOT);
        return line.contains("提取") || lower.contains("extract");
    }

    private Aspect tei$getHeldAspect() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.player == null) {
            return null;
        }
        ItemStack held = minecraft.player.inventory.getItemStack();
        if (held == null || held.isEmpty()
                || !(held.getItem() instanceof IEssentiaContainerItem)) {
            return null;
        }
        AspectList aspects = ((IEssentiaContainerItem) held.getItem()).getAspects(held);
        Aspect found = null;
        if (aspects != null) {
            for (Aspect aspect : aspects.getAspects()) {
                if (aspect == null || aspects.getAmount(aspect) <= 0) {
                    continue;
                }
                if (found != null) {
                    return null;
                }
                found = aspect;
            }
        }
        return found;
    }

    private Aspect tei$getHoveredAspect() {

        Minecraft minecraft = Minecraft.getMinecraft();
        if (!(minecraft.currentScreen instanceof GuiContainer)) {
            return null;
        }
        Slot slot = getSlotUnderMouse((GuiContainer) minecraft.currentScreen);
        if (!(slot instanceof SlotME)) {
            return null;
        }
        IAEItemStack aeStack = ((SlotME) slot).getAEStack();
        final Aspect tei$resolvedAspect = com.tei.util.EssentiaAspectResolver.getAspect(aeStack);
        if (tei$resolvedAspect != null) {
            return tei$resolvedAspect;
        }
        if (aeStack == null) {
            return null;
        }
        if (!IAEEssentiaStack.class.isInstance(aeStack)
                && !(aeStack.getItem() instanceof ItemDummyAspect)) {
            return null;
        }
        ItemStack representation = aeStack.asItemStackRepresentation();
        if (representation == null || representation.isEmpty()
                || !(representation.getItem() instanceof ItemDummyAspect)) {
            return null;
        }
        return ((ItemDummyAspect) representation.getItem()).getAspect(representation);
    }
}
