package com.tei.mixin;

import com.tei.integration.EssentiaIntegrationContext;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import nyonio.terminal_interaction_integration.network.CPacketMEMonitorableAction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import thaumcraft.api.aspects.Aspect;

import java.lang.reflect.Field;

@Mixin(value = CPacketMEMonitorableAction.Handler.class, remap = false)
public abstract class MixinTiiActionHandler {
    @Inject(method = "handleCustomInteract", at = @At("HEAD"), require = 0)
    private static void tei$captureInteract(
            CPacketMEMonitorableAction message, EntityPlayerMP player, CallbackInfo callback) {
        NBTTagCompound object = getObject(message);
        if (object != null && !object.getBoolean("hasContent")) {
            EssentiaIntegrationContext.setHeldContainer(player.inventory.getItemStack());
        } else {
            EssentiaIntegrationContext.clearHeldContainer();
        }
        if (object == null) {
            EssentiaIntegrationContext.clear();
        } else if (object.getBoolean("hasContent")) {
            // A filled container is deposited using its own Aspect. The clicked
            // terminal stack only selects the virtual resource when the container
            // is empty; using it for a filled container could simulate the wrong
            // resource and reject an otherwise valid deposit.
            EssentiaIntegrationContext.captureContainer(player.inventory.getItemStack());
        } else if (captureAspectTag(object)) {
            // The explicit field is independent of ItemStack NBT details.
        } else if (object.hasKey("resource", 10)) {
            capture(object.getCompoundTag("resource"));
        } else {
            EssentiaIntegrationContext.clear();
        }
    }

    @Inject(method = "handleCustomInteract", at = @At("RETURN"), require = 0)
    private static void tei$clearInteract(
            CPacketMEMonitorableAction message, EntityPlayerMP player, CallbackInfo callback) {
        EssentiaIntegrationContext.clear();
        EssentiaIntegrationContext.clearHeldContainer();
    }

    @Inject(method = "handleCustomOperate", at = @At("HEAD"), require = 0)
    private static void tei$captureOperate(
            CPacketMEMonitorableAction message, EntityPlayerMP player, CallbackInfo callback) {
        NBTTagCompound object = getObject(message);
        if (object != null) {
            if (!captureAspectTag(object)) {
                capture(object);
            }
        }
    }

    @Inject(method = "handleCustomOperate", at = @At("RETURN"), require = 0)
    private static void tei$clearOperate(
            CPacketMEMonitorableAction message, EntityPlayerMP player, CallbackInfo callback) {
        EssentiaIntegrationContext.clear();
    }

   private static void capture(NBTTagCompound tag) {
       try {
           EssentiaIntegrationContext.capture(new ItemStack(tag));
       } catch (Exception ignored) {
           EssentiaIntegrationContext.clear();
       }
   }

    @Unique
    private static boolean captureAspectTag(NBTTagCompound object) {
        if (object == null || !object.hasKey("teiAspect", 8)) {
            return false;
        }
        Aspect aspect = Aspect.getAspect(object.getString("teiAspect"));
        if (aspect == null) {
            EssentiaIntegrationContext.clear();
            return false;
        }
        EssentiaIntegrationContext.setAspect(aspect);
        return true;
    }

    private static NBTTagCompound getObject(CPacketMEMonitorableAction message) {
        if (message == null) {
            return null;
        }
        try {
            Field field = CPacketMEMonitorableAction.class.getDeclaredField("obj");
            field.setAccessible(true);
            return (NBTTagCompound) field.get(message);
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

}


