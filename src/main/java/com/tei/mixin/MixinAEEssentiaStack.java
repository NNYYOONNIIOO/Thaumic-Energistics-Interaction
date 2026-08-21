package com.tei.mixin;

import com.tei.integration.EssentiaIntegrationContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import thaumicenergistics.integration.appeng.AEEssentiaStack;

@Mixin(value = AEEssentiaStack.class, remap = false)
public abstract class MixinAEEssentiaStack {
    @Inject(method = "getStackSize", at = @At("HEAD"), require = 0)
    private void tei$captureAspect(CallbackInfoReturnable<Long> callback) {
        EssentiaIntegrationContext.capture((appeng.api.storage.data.IAEStack<?>) (Object) this);
    }
}


