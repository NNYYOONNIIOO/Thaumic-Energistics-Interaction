package com.tei.integration;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.storage.IMEMonitor;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.channels.IItemStorageChannel;
import appeng.api.storage.data.IAEItemStack;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

/** Performs the physical empty-phial leg of a virtual essentia output. */
public final class EssentiaNetworkAccess {
    private EssentiaNetworkAccess() {
    }

    public static boolean consumeEmptyPhial(IStorageGrid grid, IActionSource source) {
        return transferEmptyPhial(grid, source, Actionable.MODULATE) >= 1L;
    }

    public static boolean returnEmptyPhial(IStorageGrid grid, IActionSource source) {
        if (grid == null || source == null) {
            return false;
        }
        IItemStorageChannel channel = AEApi.instance().storage()
                .getStorageChannel(IItemStorageChannel.class);
        IMEMonitor monitor = grid.getInventory(channel);
        if (monitor == null) {
            return false;
        }
        IAEItemStack stack = createEmptyPhial(channel);
        if (stack == null) {
            return false;
        }
        IAEItemStack remainder = (IAEItemStack) monitor.injectItems(
                stack, Actionable.MODULATE, source);
        return remainder == null || remainder.getStackSize() < 1L;
    }

    private static long transferEmptyPhial(
            IStorageGrid grid, IActionSource source, Actionable action) {
        if (grid == null || source == null) {
            return 0L;
        }
        IItemStorageChannel channel = AEApi.instance().storage()
                .getStorageChannel(IItemStorageChannel.class);
        IMEMonitor monitor = grid.getInventory(channel);
        if (monitor == null) {
            return 0L;
        }
        IAEItemStack stack = createEmptyPhial(channel);
        if (stack == null) {
            return 0L;
        }
        IAEItemStack result = (IAEItemStack) monitor.extractItems(
                stack, action, source);
        return result == null ? 0L : result.getStackSize();
    }

    private static IAEItemStack createEmptyPhial(IItemStorageChannel channel) {
        Item phial = ForgeRegistries.ITEMS.getValue(
                new ResourceLocation("thaumcraft", "phial"));
        if (phial == null) {
            return null;
        }
        return channel.createStack(new ItemStack(phial, 1, 0));
    }
}
