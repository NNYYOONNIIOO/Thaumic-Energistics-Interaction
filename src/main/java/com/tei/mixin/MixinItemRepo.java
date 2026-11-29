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

    /**
     * The old implementation searched {@link #list} for every entry in
     * {@link #view}. A large terminal therefore made updateView quadratic,
     * and every comparison also allocated a virtual dummy-aspect stack. Keep
     * the small set of essentia stacks indexed by Aspect instead.
    */
    @org.spongepowered.asm.mixin.Unique
    private Map<Aspect, IAEItemStack> tei$essentiaByAspect;

    @org.spongepowered.asm.mixin.Unique
    private boolean tei$essentiaIndexDirty = true;

    @org.spongepowered.asm.mixin.Unique
    private boolean tei$essentiaAmountsDirty = true;

    /**
     * ItemRepo uses the same parameter for findPrecise(), add(), and the
     * subsequent merge. Normalize the method parameter once at the entry so
     * all three operations use the same concrete Aspect-bearing AE stack.
     */
    @org.spongepowered.asm.mixin.injection.ModifyVariable(
            method = "postUpdate", at = @At("HEAD"), argsOnly = true,
            ordinal = 0, require = 1)
    private IAEItemStack tei$normalizeEssentiaUpdate(IAEItemStack stack) {
        return com.tei.util.EssentiaAspectResolver.normalize(stack);
    }

    /**
     * ItemRepo populates the visible list through its private addIAE helper.
     * Normalize that path too, so initial view construction preserves Aspect
     * identity just like live postUpdate calls.
     */
    @org.spongepowered.asm.mixin.injection.ModifyVariable(
            method = "addIAE", at = @At("HEAD"), argsOnly = true,
            ordinal = 0, require = 1)
    private IAEItemStack tei$normalizeEssentiaAdd(IAEItemStack stack) {
        return com.tei.util.EssentiaAspectResolver.normalize(stack);
    }

    @Inject(method = "postUpdate", at = @At("RETURN"), require = 0)
    private void tei$invalidateEssentiaIndex(
            IAEItemStack stack, CallbackInfo callback) {
        if (this.tei$isEssentiaVirtual(stack)) {
            this.tei$essentiaIndexDirty = true;
            this.tei$essentiaAmountsDirty = true;
        }
    }

    @Inject(method = "clear", at = @At("RETURN"), require = 0)
    private void tei$invalidateEssentiaIndexOnClear(CallbackInfo callback) {
        this.tei$essentiaIndexDirty = true;
        this.tei$essentiaAmountsDirty = true;
    }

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

    // List.sort is reached only when AE2 actually rebuilds its view. An
    // unchanged updateView (including while Shift freezes it) does no scan.
    @Inject(method = "updateView", at = @At(value = "INVOKE",
            target = "Ljava/util/List;sort(Ljava/util/Comparator;)V",
            shift = At.Shift.AFTER), require = 1)
    private void tei$restoreEssentiaViewAmounts(CallbackInfo callback) {
        this.tei$normalizeEssentiaView();
    }

    @Inject(method = "updateView", at = @At("RETURN"), require = 1)
    private void tei$publishEssentiaAmounts(CallbackInfo callback) {
        if (this.tei$essentiaAmountsDirty || !EssentiaDisplayAmounts.isOwner(this)) {
            this.tei$recordEssentiaAmounts();
        }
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

    private void tei$recordEssentiaAmounts() {
        this.tei$ensureEssentiaIndex();
        EssentiaDisplayAmounts.clear(this);
        for (Map.Entry<Aspect, IAEItemStack> entry
                : this.tei$essentiaByAspect.entrySet()) {
            IAEItemStack candidate = entry.getValue();
            if (candidate != null && candidate.getStackSize() > 0L) {
                EssentiaDisplayAmounts.set(entry.getKey(), candidate.getStackSize());
            }
        }
        this.tei$essentiaAmountsDirty = false;
    }

    private void tei$normalizeEssentiaView() {
        if (this.view == null) {
            return;
        }

        this.tei$ensureEssentiaIndex();
        if (this.tei$essentiaByAspect.isEmpty()) {
            return;
        }

        for (int index = 0; index < this.view.size(); index++) {
            IAEItemStack visible = this.view.get(index);
            Aspect aspect = this.tei$getEssentiaAspect(visible);
            if (aspect == null) {
                continue;
            }
            IAEItemStack stored = this.tei$essentiaByAspect.get(aspect);
            if (stored != null && stored.getStackSize() > 0L
                    && visible != null && visible.getStackSize() != stored.getStackSize()) {
                this.view.set(index, visible.copy().setStackSize(stored.getStackSize()));
            }
        }
    }

    private IAEItemStack tei$findStoredEssentiaStack(IAEItemStack visible) {
        // A normal slot lookup must not rebuild a dirty essentia index.
        if (!this.tei$isEssentiaVirtual(visible) || this.list == null) {
            return null;
        }

        Aspect visibleAspect = this.tei$getEssentiaAspect(visible);
        if (visibleAspect != null) {
            this.tei$ensureEssentiaIndex();
            IAEItemStack indexed = this.tei$essentiaByAspect.get(visibleAspect);
            if (indexed != null && indexed.getStackSize() > 0L) {
                return indexed;
            }
        }
        return null;
    }

    @org.spongepowered.asm.mixin.Unique
    private void tei$ensureEssentiaIndex() {
        if (this.tei$essentiaByAspect == null) {
            this.tei$essentiaByAspect = new HashMap<Aspect, IAEItemStack>();
            this.tei$essentiaIndexDirty = true;
        }
        if (!this.tei$essentiaIndexDirty) {
            return;
        }

        this.tei$essentiaByAspect.clear();
        if (this.list != null) {
            for (IAEItemStack candidate : this.list) {
                if (!this.tei$isUsableEssentia(candidate)) {
                    continue;
                }
                Aspect aspect = this.tei$getEssentiaAspect(candidate);
                if (aspect != null) {
                    this.tei$essentiaByAspect.put(aspect, candidate);
                }
            }
        }
        this.tei$essentiaIndexDirty = false;
    }

    private boolean tei$isUsableEssentia(IAEItemStack stack) {
        return stack != null && stack.getStackSize() > 0L
                && this.tei$isEssentiaVirtual(stack);
    }

    private ItemStack tei$getRepresentation(IAEItemStack stack) {
        if (stack == null) {
            return ItemStack.EMPTY;
        }
        // getItem() is already part of the IAEItemStack key and is much
        // cheaper than materialising a definition for ordinary items.
        net.minecraft.item.Item item = stack.getItem();
        if (!IAEEssentiaStack.class.isInstance(stack)
                && item != null && !(item instanceof ItemDummyAspect)) {
            return ItemStack.EMPTY;
        }
        // AE2's item stacks expose their immutable definition directly. Using
        // it avoids allocating a copied ItemStack for every repository entry.
        ItemStack definition = stack.getDefinition();
        if (definition != null && !definition.isEmpty()) {
            return definition;
        }
        ItemStack representation = stack.asItemStackRepresentation();
        return representation == null ? ItemStack.EMPTY : representation;
    }

    private Aspect tei$getEssentiaAspect(IAEItemStack stack) {
        if (!this.tei$isEssentiaVirtual(stack)) {
            return null;
        }
        final Aspect tei$resolvedAspect = com.tei.util.EssentiaAspectResolver.getAspect(stack);
        if (tei$resolvedAspect != null) {
            return tei$resolvedAspect;
        }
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
