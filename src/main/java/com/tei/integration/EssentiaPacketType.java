package com.tei.integration;

import appeng.api.AEApi;
import appeng.api.storage.channels.IItemStorageChannel;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IAEStack;
import net.minecraft.item.ItemStack;
import thaumcraft.api.aspects.Aspect;
import thaumicenergistics.api.EssentiaStack;
import thaumicenergistics.api.ThEApi;
import thaumicenergistics.api.storage.IAEEssentiaStack;
import thaumicenergistics.api.storage.IEssentiaStorageChannel;
import thaumicenergistics.item.ItemDummyAspect;
import nyonio.terminal_interaction_integration.api.IPacketType;

import java.util.Optional;

/** TII representation of one Aspect-bearing virtual essentia resource. */
public final class EssentiaPacketType implements IPacketType {
    public static final EssentiaPacketType INSTANCE = new EssentiaPacketType();
    public static final String NAME = "thaumic_energistics_interaction:essentia";

    private EssentiaPacketType() {
    }

    @Override
    public String getName() {
        return NAME;
    }

    @Override
    public String getDisplayName() {
        Aspect aspect = EssentiaIntegrationContext.getAspect();
        return aspect == null ? "Essentia" : aspect.getName();
    }

    @Override
    public boolean isPacket(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof ItemDummyAspect)) {
            return false;
        }
        ItemDummyAspect dummy = (ItemDummyAspect) stack.getItem();
        Aspect aspect = dummy.getAspect(stack);
        if (aspect == null) {
            return false;
        }
        EssentiaIntegrationContext.setAspect(aspect);
        // TII calls isPacket() itself while handling its native right-click
        // container interaction. Preserve the selected virtual stack here so
        // the packet mixin can attach its Aspect NBT without replacing TII's
        // GUI or network handling.
        EssentiaIntegrationContext.setResource(stack);
        return true;
    }

    @Override
    public long getAmount(ItemStack stack) {
        return stack == null || stack.isEmpty() ? 0 : stack.getCount();
    }

    @Override
    public IAEItemStack createAEStack(long amount) {
        if (amount <= 0) {
            return null;
        }
        ItemStack display = createDisplayStack();
        if (display.isEmpty()) {
            return null;
        }
        IAEItemStack result = AEApi.instance().storage()
                .getStorageChannel(IItemStorageChannel.class)
                .createStack(display);
        return result == null ? null : result.setStackSize(amount);
    }

    @Override
    public ItemStack createItemStack(long amount) {
        ItemStack result = createDisplayStack();
        if (!result.isEmpty()) {
            result.setCount((int) Math.min(64L, Math.max(1L, amount)));
        }
        return result;
    }

    @Override
    public IAEStack<?> createResourceStack(long amount) {
        Aspect aspect = EssentiaIntegrationContext.getAspect();
        if (aspect == null || amount <= 0) {
            return null;
        }
        long safeAmount = Math.min(Integer.MAX_VALUE, amount);
        IEssentiaStorageChannel channel = AEApi.instance().storage()
                .getStorageChannel(IEssentiaStorageChannel.class);
        IAEEssentiaStack result = channel.createStack(
                new EssentiaStack(aspect, (int) safeAmount));
        return result == null ? null : result.setStackSize(amount);
    }

    private ItemStack createDisplayStack() {
        Optional<ItemStack> optional = ThEApi.instance().items().dummyAspect().maybeStack(1);
        ItemStack display = optional.orElse(ItemStack.EMPTY);
        if (display.isEmpty()) {
            return display;
        }
        Aspect aspect = EssentiaIntegrationContext.getAspect();
        if (aspect == null) {
            // The registered Forge fluid uses static water textures as the final fallback.
            aspect = Aspect.WATER;
        }
        ((ItemDummyAspect) display.getItem()).setAspect(display, aspect);
        return display;
    }
}


