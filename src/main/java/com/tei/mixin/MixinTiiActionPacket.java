package com.tei.mixin;

import com.tei.integration.EssentiaIntegrationContext;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import nyonio.terminal_interaction_integration.network.CPacketMEMonitorableAction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import thaumcraft.api.aspects.Aspect;
import thaumicenergistics.item.ItemDummyAspect;

/** Adds Aspect NBT to TII's own custom interaction packet without replacing it. */
@Mixin(value = CPacketMEMonitorableAction.class, remap = false)
public abstract class MixinTiiActionPacket {
    @Shadow private byte type;
    @Shadow private NBTTagCompound obj;

    @Inject(method = "<init>(BLnet/minecraft/nbt/NBTTagCompound;)V", at = @At("TAIL"), require = 0)
    private void tei$writeResourceNbt(
            byte packetType, NBTTagCompound object, CallbackInfo callback) {
        if ((this.type != CPacketMEMonitorableAction.CUSTOM_INTERACT
                && this.type != CPacketMEMonitorableAction.CUSTOM_OPERATE)
                || this.obj == null) {
            return;
        }

        ItemStack resource = EssentiaIntegrationContext.getResource();
        Aspect aspect = EssentiaIntegrationContext.getAspect();
        if (aspect == null && !resource.isEmpty()
                && resource.getItem() instanceof ItemDummyAspect) {
            aspect = ((ItemDummyAspect) resource.getItem()).getAspect(resource);
        }
        if (aspect != null) {
            this.obj.setString("teiAspect", aspect.getTag());
        }
        if (!resource.isEmpty()) {
            this.obj.setTag("resource", resource.writeToNBT(new NBTTagCompound()));
        }
        EssentiaIntegrationContext.clear();
    }
}


