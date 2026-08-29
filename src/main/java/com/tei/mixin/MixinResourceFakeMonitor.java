package com.tei.mixin;

import com.tei.integration.EssentiaIntegrationContext;
import appeng.api.AEApi;
import appeng.api.storage.IStorageChannel;
import appeng.api.storage.data.IAEItemStack;
import nyonio.terminal_interaction_integration.ae2.ResourceFakeMonitor;
import appeng.api.storage.data.IItemList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import appeng.api.storage.data.IAEStack;
import thaumicenergistics.api.storage.IEssentiaStorageChannel;

/**
 * Keeps the Aspect attached while TII converts each stored essentia stack to
 * the item-channel display stack used by an ME terminal.
 *
 * TII's packet API receives only the amount in createAEStack(long). Capture
 * the source stack at the exact call site immediately before that conversion,
 * rather than relying solely on a method hook in one concrete stack class.
 */
@Mixin(value = ResourceFakeMonitor.class, remap = false, priority = 900)
public abstract class MixinResourceFakeMonitor {
    @Shadow
    @Final
    private IStorageChannel<?> resourceChannel;

    /**
     * CrazyAE adds this helper to ResourceFakeMonitor and uses it to replace
     * every TII resource list with one unified stack. That is valid for its
     * own flux/mana bridges, but it collapses distinct Thaumcraft Aspects.
     * The injection is optional so TEI remains compatible when CrazyAE is not
     * installed.
     */
    @Inject(
            method = "nyonification$replaceWithUnifiedResource",
            at = @At("HEAD"),
            cancellable = true,
            require = 0,
            remap = false)
    private void tei$keepEssentiaEntries(
            IItemList<IAEItemStack> result,
            CallbackInfoReturnable<Boolean> callback) {
        if (this.tei$isEssentiaMonitor()) {
            callback.setReturnValue(Boolean.FALSE);
        }
    }

    @org.spongepowered.asm.mixin.Unique
    private boolean tei$isEssentiaMonitor() {
        try {
            IStorageChannel<?> essentiaChannel = AEApi.instance().storage()
                    .getStorageChannel(IEssentiaStorageChannel.class);
            return this.resourceChannel == essentiaChannel;
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Redirect(
            method = "getAvailableItemsSnapshot",
            at = @At(value = "INVOKE",
                    target = "Lappeng/api/storage/data/IAEStack;getStackSize()J"),
            require = 1)
    private long tei$captureSourceAspect(IAEStack<?> stack) {
        EssentiaIntegrationContext.capture(stack);
        return stack.getStackSize();
    }
}
