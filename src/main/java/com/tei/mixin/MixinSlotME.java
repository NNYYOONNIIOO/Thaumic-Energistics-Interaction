package com.tei.mixin;

import com.tei.integration.EssentiaDisplayAmounts;
import appeng.api.storage.data.IAEItemStack;
import appeng.client.me.SlotME;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import thaumcraft.api.aspects.Aspect;
import thaumicenergistics.api.storage.IAEEssentiaStack;
import thaumicenergistics.item.ItemDummyAspect;

/**
 * Restores the real virtual-essentia amount at the SlotME boundary.
 * AE2's native StackSizeRenderer then receives the same kind of stack
 * that Thaumic Energistics passes to GenericStackSizeRenderer.
 */
@Mixin(value = SlotME.class, remap = false)
public abstract class MixinSlotME {
    @Inject(method = "getAEStack", at = @At("RETURN"),
            cancellable = true, require = 1)
    private void tei$restoreEssentiaAmount(
            CallbackInfoReturnable<IAEItemStack> callback) {
        IAEItemStack visible = callback.getReturnValue();
        if (visible == null || visible.getStackSize() > 0L) {
            return;
        }

        Aspect aspect = this.tei$getEssentiaAspect(visible);
        if (aspect == null) {
            return;
        }

        long amount = EssentiaDisplayAmounts.get(aspect);

        if (amount > 0L) {
            callback.setReturnValue(visible.copy().setStackSize(amount));
        }
    }

    @Unique
    private Aspect tei$getEssentiaAspect(IAEItemStack stack) {
        final Aspect tei$resolvedAspect = com.tei.util.EssentiaAspectResolver.getAspect(stack);
        if (tei$resolvedAspect != null) {
            return tei$resolvedAspect;
        }
        if (!this.tei$isEssentiaVirtual(stack)) {
            return null;
        }
        ItemStack representation = this.tei$getRepresentation(stack);
        if (representation.isEmpty() || !(representation.getItem() instanceof ItemDummyAspect)) {
            return null;
        }
        return ((ItemDummyAspect) representation.getItem()).getAspect(representation);
    }

    @Unique
    private boolean tei$isEssentiaVirtual(IAEItemStack stack) {
        return stack != null
                && (IAEEssentiaStack.class.isInstance(stack)
                || stack.getItem() instanceof ItemDummyAspect);
    }

    @Unique
    private ItemStack tei$getRepresentation(IAEItemStack stack) {
        if (stack == null) {
            return ItemStack.EMPTY;
        }

        net.minecraft.item.Item item = stack.getItem();
        if (!IAEEssentiaStack.class.isInstance(stack)
                && item != null && !(item instanceof ItemDummyAspect)) {
            return ItemStack.EMPTY;
        }
        ItemStack definition = stack.getDefinition();
        if (definition != null && !definition.isEmpty()) {
            return definition;
        }
        ItemStack representation = stack.asItemStackRepresentation();
        return representation == null ? ItemStack.EMPTY : representation;
    }
}
