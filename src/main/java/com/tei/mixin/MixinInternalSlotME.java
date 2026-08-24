package com.tei.mixin;

import com.tei.integration.EssentiaDisplayAmounts;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import appeng.client.me.InternalSlotME;
import appeng.client.me.ItemRepo;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import thaumcraft.api.aspects.Aspect;
import thaumicenergistics.api.storage.IAEEssentiaStack;
import thaumicenergistics.item.ItemDummyAspect;

/**
 * Restores the amount at the same boundary used by AE2's native terminal:
 * InternalSlotME obtains the reference stack immediately before SlotME and
 * the GUI renderer consume it.
 */
@Mixin(value = InternalSlotME.class, remap = false)
public abstract class MixinInternalSlotME {
    @Shadow
    @Final
    private ItemRepo repo;

    @Inject(method = "getAEStack", at = @At("RETURN"),
            cancellable = true, require = 1)
    private void tei$restoreEssentiaAmount(
            CallbackInfoReturnable<IAEItemStack> callback) {
        IAEItemStack visible = callback.getReturnValue();
        if (visible == null) {
            return;
        }

        Aspect aspect = this.tei$getEssentiaAspect(visible);
        if (aspect == null) {
            return;
        }

        long amount = EssentiaDisplayAmounts.get(aspect);
        if (amount <= 0L && this.repo != null) {
            IAEItemStack stored = this.tei$findStoredEssentiaStack(
                    this.repo.getList(), aspect);
            if (stored != null) {
                amount = stored.getStackSize();
                EssentiaDisplayAmounts.set(aspect, amount);
            }
        }

        if (amount > 0L && visible.getStackSize() != amount) {
            callback.setReturnValue(visible.copy().setStackSize(amount));
        }
    }

    @Unique
    private IAEItemStack tei$findStoredEssentiaStack(
            IItemList<IAEItemStack> list, Aspect aspect) {
        if (list == null) {
            return null;
        }

        for (IAEItemStack candidate : list) {
            if (candidate == null || candidate.getStackSize() <= 0L) {
                continue;
            }
            if (aspect.equals(this.tei$getEssentiaAspect(candidate))) {
                return candidate;
            }
        }
        return null;
    }

    @Unique
    private Aspect tei$getEssentiaAspect(IAEItemStack stack) {
        if (!this.tei$isEssentiaVirtual(stack)) {
            return null;
        }
        ItemStack representation = this.tei$getRepresentation(stack);
        if (representation.isEmpty()
                || !(representation.getItem() instanceof ItemDummyAspect)) {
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

        ItemStack representation = stack.asItemStackRepresentation();
        if (representation != null
                && representation.getItem() instanceof ItemDummyAspect) {
            return representation;
        }

        IAEItemStack copy = stack.copy();
        if (copy == null) {
            return ItemStack.EMPTY;
        }
        copy.setStackSize(1L);
        representation = copy.asItemStackRepresentation();
        return representation == null ? ItemStack.EMPTY : representation;
    }
}
