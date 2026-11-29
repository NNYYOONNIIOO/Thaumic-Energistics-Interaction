package com.tei.mixin;

import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.container.implementations.ContainerMEMonitorable;
import appeng.me.helpers.PlayerSource;
import com.tei.integration.EssentiaIntegrationContext;
import com.tei.integration.EssentiaNetworkAccess;
import com.tei.integration.EssentiaPacketType;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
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

    @Inject(method = "handleCustomOperate", at = @At("HEAD"),
            cancellable = true, require = 0)
    private static void tei$captureOperate(
            CPacketMEMonitorableAction message, EntityPlayerMP player, CallbackInfo callback) {
        NBTTagCompound object = getObject(message);
        if (object != null) {
            if (!captureAspectTag(object)) {
                capture(object);
            }
            if (EssentiaPacketType.NAME.equals(object.getString("packetType"))
                    && !tei$beginEssentiaOutput(player)) {
                EssentiaIntegrationContext.clearOutputOperation();
                EssentiaIntegrationContext.clear();
                callback.cancel();
            }
        }
    }

    @Inject(method = "handleCustomOperate", at = @At("RETURN"), require = 0)
    private static void tei$clearOperate(
            CPacketMEMonitorableAction message, EntityPlayerMP player, CallbackInfo callback) {
        if (EssentiaIntegrationContext.isOutputContainerReserved()
                && !EssentiaIntegrationContext.isOutputCommitted()) {
            EssentiaNetworkAccess.returnEmptyPhial(
                    EssentiaIntegrationContext.getOutputGrid(),
                    EssentiaIntegrationContext.getOutputSource());
        }
        EssentiaIntegrationContext.clearOutputOperation();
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

    @Unique
    private static boolean tei$beginEssentiaOutput(EntityPlayerMP player) {
        if (player == null || !player.inventory.getItemStack().isEmpty()) {
            return false;
        }
        Container open = player.openContainer;
        if (!(open instanceof ContainerMEMonitorable)) {
            return false;
        }
        try {
            ContainerMEMonitorable monitorable = (ContainerMEMonitorable) open;
            IStorageGrid storage = monitorable.getNetworkNode().getGrid()
                    .getCache(IStorageGrid.class);
            IActionSource source = new PlayerSource(
                    player, (IActionHost) monitorable.getTarget());
            if (storage == null) {
                return false;
            }
            EssentiaIntegrationContext.beginOutputOperation(storage, source);
            if (!EssentiaNetworkAccess.consumeEmptyPhial(storage, source)) {
                EssentiaIntegrationContext.clearOutputOperation();
                return false;
            }
            EssentiaIntegrationContext.markOutputContainerReserved();
            return true;
        } catch (RuntimeException ignored) {
            EssentiaIntegrationContext.clearOutputOperation();
            return false;
        }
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
