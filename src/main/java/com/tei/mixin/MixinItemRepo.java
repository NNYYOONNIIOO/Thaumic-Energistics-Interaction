package com.tei.mixin;

import com.tei.integration.EssentiaDisplayAmounts;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IAEStack;
import appeng.client.me.ItemRepo;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import thaumcraft.api.aspects.Aspect;
import thaumicenergistics.api.storage.IAEEssentiaStack;
import thaumicenergistics.item.ItemDummyAspect;

import java.util.HashMap;
import java.util.Map;

/**
 * Keeps virtual essentia amounts on the IAEItemStack that SlotME exposes.
 * AEBaseGui then uses AE2's own StackSizeRenderer, just like the native item
 * terminal. No custom amount format is introduced here.
 */
@Mixin(value = ItemRepo.class, remap = false)
public abstract class MixinItemRepo {
    @org.spongepowered.asm.mixin.Shadow
    @org.spongepowered.asm.mixin.Final
    private appeng.api.storage.data.IItemList<IAEItemStack> list;

    @org.spongepowered.asm.mixin.Shadow
    private java.util.List<IAEItemStack> view;

    @Redirect(
            method = "addIAE",
            at = @At(value = "INVOKE",
                    target = "Lappeng/api/storage/data/IAEItemStack;setStackSize(J)Lappeng/api/storage/data/IAEItemStack;"),
            require = 0)
    private IAEItemStack tei$preserveEssentiaAmount(
            IAEItemStack stack, long amount) {
        if (amount == 0L && this.tei$isEssentiaVirtual(stack)) {
            return stack;
        }
        return stack.setStackSize(amount);
    }

    @Redirect(
            method = "addIAE",
            at = @At(value = "INVOKE",
                    target = "Lappeng/api/storage/data/IAEStack;setStackSize(J)Lappeng/api/storage/data/IAEStack;"),
            require = 0)
    private IAEStack<?> tei$preserveEssentiaAmountBase(
            IAEStack<?> stack, long amount) {
        if (amount == 0L && stack instanceof IAEItemStack
                && this.tei$isEssentiaVirtual((IAEItemStack) stack)) {
            return stack;
        }
        return stack.setStackSize(amount);
    }

    /**
     * AE2 adds the final display copy to ItemRepo.view at this boundary.
     * Replace only a zero-sized virtual essentia copy with the matching stored
     * amount, leaving AE2's native StackSizeRenderer responsible for drawing.
     */
    @ModifyArg(
            method = "addIAE",
            at = @At(value = "INVOKE",
                    target = "Ljava/util/List;add(Ljava/lang/Object;)Z"),
            index = 0,
            require = 0)
    private Object tei$restoreEssentiaViewArgument(Object value) {
        if (!(value instanceof IAEItemStack)) {
            return value;
        }

        IAEItemStack visible = (IAEItemStack) value;
        IAEItemStack stored = this.tei$findStoredEssentiaStack(visible);
        if (stored != null && stored.getStackSize() > 0L
                && visible.getStackSize() != stored.getStackSize()) {
            return visible.copy().setStackSize(stored.getStackSize());
        }
        return value;
    }

    @Inject(method = "updateView", at = @At("RETURN"), require = 1)
    private void tei$restoreEssentiaViewAmounts(CallbackInfo callback) {
        Map<Aspect, IAEItemStack> storedByAspect =
                this.tei$recordEssentiaAmounts();
        this.tei$normalizeEssentiaView(storedByAspect);
    }

    @Inject(method = "getReferenceItem", at = @At("RETURN"), cancellable = true, require = 1)
    private void tei$restoreEssentiaReference(
            int index, CallbackInfoReturnable<IAEItemStack> callback) {
        IAEItemStack visible = callback.getReturnValue();
        IAEItemStack stored = this.tei$findStoredEssentiaStack(visible);
        if (stored != null && stored.getStackSize() > 0L
                && visible != null && visible.getStackSize() != stored.getStackSize()) {
            callback.setReturnValue(visible.copy().setStackSize(stored.getStackSize()));
        }
    }

    @Inject(method = "getItemCount", at = @At("RETURN"), cancellable = true, require = 1)
    private void tei$restoreEssentiaItemCount(
            IAEItemStack visible, CallbackInfoReturnable<Long> callback) {
        IAEItemStack stored = this.tei$findStoredEssentiaStack(visible);
        if (stored != null && stored.getStackSize() > 0L) {
            EssentiaDisplayAmounts.set(
                    this.tei$getEssentiaAspect(stored), stored.getStackSize());
            callback.setReturnValue(stored.getStackSize());
        }
    }

    private Map<Aspect, IAEItemStack> tei$recordEssentiaAmounts() {
        Map<Aspect, IAEItemStack> storedByAspect =
                new HashMap<Aspect, IAEItemStack>();
        EssentiaDisplayAmounts.clear();
        if (this.list == null) {
            return storedByAspect;
        }

        for (IAEItemStack candidate : this.list) {
            if (candidate == null || candidate.getStackSize() <= 0L) {
                continue;
            }
            Aspect aspect = this.tei$getEssentiaAspect(candidate);
            if (aspect == null) {
                continue;
            }
            storedByAspect.put(aspect, candidate);
            EssentiaDisplayAmounts.set(
                    aspect, candidate.getStackSize());
        }
        return storedByAspect;
    }

    private void tei$normalizeEssentiaView(
            Map<Aspect, IAEItemStack> storedByAspect) {
        if (this.view == null || storedByAspect == null
                || storedByAspect.isEmpty()) {
            return;
        }

        for (int index = 0; index < this.view.size(); index++) {
            IAEItemStack visible = this.view.get(index);
            Aspect aspect = this.tei$getEssentiaAspect(visible);
            if (aspect == null) {
                continue;
            }
            IAEItemStack stored = storedByAspect.get(aspect);
            if (stored != null && stored.getStackSize() > 0L
                    && visible != null && visible.getStackSize() != stored.getStackSize()) {
                this.view.set(index, visible.copy().setStackSize(stored.getStackSize()));
            }
        }
    }

    private IAEItemStack tei$findStoredEssentiaStack(IAEItemStack visible) {
        if (visible == null || this.list == null) {
            return null;
        }

        Aspect visibleAspect = this.tei$getEssentiaAspect(visible);
        if (visibleAspect == null) {
            return null;
        }

        IAEItemStack precise = this.list.findPrecise(visible);
        if (this.tei$isUsableEssentia(precise)
                && visibleAspect.equals(this.tei$getEssentiaAspect(precise))) {
            return precise;
        }

        for (IAEItemStack candidate : this.list) {
            if (!this.tei$isUsableEssentia(candidate)) {
                continue;
            }

            Aspect candidateAspect = this.tei$getEssentiaAspect(candidate);
            if (visibleAspect.equals(candidateAspect)) {
                return candidate;
            }
        }
        return null;
    }

    private boolean tei$isUsableEssentia(IAEItemStack stack) {
        return stack != null && stack.getStackSize() > 0L
                && this.tei$isEssentiaVirtual(stack);
    }

    private ItemStack tei$getRepresentation(IAEItemStack stack) {
        if (stack == null) {
            return ItemStack.EMPTY;
        }
        ItemStack representation = stack.asItemStackRepresentation();
        if (representation != null && representation.getItem() instanceof ItemDummyAspect) {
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

    private Aspect tei$getEssentiaAspect(IAEItemStack stack) {
        ItemStack representation = this.tei$getRepresentation(stack);
        if (representation.isEmpty() || !(representation.getItem() instanceof ItemDummyAspect)) {
            return null;
        }
        return ((ItemDummyAspect) representation.getItem()).getAspect(representation);
    }

    private boolean tei$isEssentiaVirtual(IAEItemStack stack) {
        return stack != null
                && (IAEEssentiaStack.class.isInstance(stack)
                || stack.getItem() instanceof ItemDummyAspect);
    }
}
