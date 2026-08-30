package com.tei.util;

import appeng.api.storage.data.IAEItemStack;
import thaumicenergistics.api.storage.IAEEssentiaStack;
import thaumcraft.api.aspects.Aspect;
import thaumicenergistics.item.ItemDummyAspect;
import appeng.util.item.AEItemStack;
import net.minecraft.item.ItemStack;

/** Resolves the identity of an essentia stack without collapsing distinct aspects. */
public final class EssentiaAspectResolver {
    private EssentiaAspectResolver() {
    }

    public static Aspect getAspect(IAEItemStack stack) {
        if (stack == null) {
            return null;
        }

        // Ordinary AE2 item stacks are not essentia. Keep them out of the
        // representation/definition path used by the terminal render loop.
        if (!IAEEssentiaStack.class.isInstance(stack)
                && !(stack.getItem() instanceof ItemDummyAspect)) {
            return null;
        }

        if (IAEEssentiaStack.class.isInstance(stack)) {
            try {
                final Aspect aspect = ((IAEEssentiaStack) (Object) stack).getAspect();
                if (aspect != null) {
                    return aspect;
                }
            } catch (Throwable ignored) {
                // Fall back to the item representation for non-standard stack implementations.
            }
        }

        final Aspect representationAspect = getAspectFromItemStack(safeRepresentation(stack));
        if (representationAspect != null) {
            return representationAspect;
        }
        return getAspectFromItemStack(safeDefinition(stack));
    }

    /**
     * Creates an item-channel key whose definition contains the concrete
     * dummy-aspect NBT. This must happen before ItemRepo.findPrecise(), not
     * after the repository has already merged two source entries.
     */
    public static IAEItemStack normalize(IAEItemStack stack) {
        if (stack == null) {
            return null;
        }

        final Aspect aspect = getAspect(stack);
        if (aspect == null) {
            return stack;
        }

        final ItemStack representation = safeRepresentation(stack);
        if (representation == null || representation.isEmpty()
                || !(representation.getItem() instanceof ItemDummyAspect)) {
            return stack;
        }

        try {
            final IAEItemStack normalized = AEItemStack.fromItemStack(representation);
            if (normalized == null) {
                return stack;
            }
            return normalized.setStackSize(stack.getStackSize());
        } catch (Throwable ignored) {
            return stack;
        }
    }

    private static ItemStack safeRepresentation(IAEItemStack stack) {
        try {
            return stack.asItemStackRepresentation();
        } catch (Throwable ignored) {
            return ItemStack.EMPTY;
        }
    }

    private static ItemStack safeDefinition(IAEItemStack stack) {
        try {
            return stack.getDefinition();
        } catch (Throwable ignored) {
            return ItemStack.EMPTY;
        }
    }

    private static Aspect getAspectFromItemStack(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof ItemDummyAspect)) {
            return null;
        }
        try {
            return ((ItemDummyAspect) stack.getItem()).getAspect(stack);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
