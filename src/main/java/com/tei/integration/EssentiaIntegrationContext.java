package com.tei.integration;

import appeng.api.networking.security.IActionSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.data.IAEStack;
import net.minecraft.item.ItemStack;
import thaumcraft.api.aspects.Aspect;
import thaumcraft.api.aspects.AspectList;
import thaumcraft.api.aspects.IEssentiaContainerItem;
import thaumicenergistics.api.storage.IAEEssentiaStack;
import thaumicenergistics.item.ItemDummyAspect;

/** Keeps the resource identity while TII's amount-only API performs a conversion. */
public final class EssentiaIntegrationContext {
    private static final ThreadLocal<Aspect> ASPECT = new ThreadLocal<Aspect>();
    private static final ThreadLocal<ItemStack> RESOURCE = new ThreadLocal<ItemStack>();
    private static final ThreadLocal<ItemStack> HELD_CONTAINER = new ThreadLocal<ItemStack>();
    private static final ThreadLocal<IStorageGrid> OUTPUT_GRID =
            new ThreadLocal<IStorageGrid>();
    private static final ThreadLocal<IActionSource> OUTPUT_SOURCE =
            new ThreadLocal<IActionSource>();
    private static final ThreadLocal<Boolean> OUTPUT_RESERVED =
            new ThreadLocal<Boolean>();
    private static final ThreadLocal<Boolean> OUTPUT_COMMITTED =
            new ThreadLocal<Boolean>();

    private EssentiaIntegrationContext() {
    }

    public static void capture(IAEStack<?> stack) {
        if (stack instanceof IAEEssentiaStack) {
            setAspect(((IAEEssentiaStack) stack).getAspect());
        }
    }

    public static void capture(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        if (stack.getItem() instanceof ItemDummyAspect) {
            setAspect(((ItemDummyAspect) stack.getItem()).getAspect(stack));
        }
    }

    public static void captureContainer(ItemStack stack) {
        if (stack == null || stack.isEmpty()
                || !(stack.getItem() instanceof IEssentiaContainerItem)) {
            clear();
            return;
        }
        AspectList aspects = ((IEssentiaContainerItem) stack.getItem()).getAspects(stack);
        Aspect found = null;
        for (Aspect aspect : aspects == null ? new Aspect[0] : aspects.getAspects()) {
            if (aspect == null || aspects.getAmount(aspect) <= 0) {
                continue;
            }
            if (found != null) {
                clear();
                return;
            }
            found = aspect;
        }
        if (found == null) {
            clear();
        } else {
            setAspect(found);
        }
    }

    public static Aspect getAspect() {
        return ASPECT.get();
    }

    public static void setAspect(Aspect aspect) {
        if (aspect == null) {
            ASPECT.remove();
        } else {
            ASPECT.set(aspect);
        }
    }

    public static void setResource(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            RESOURCE.remove();
        } else {
            RESOURCE.set(stack.copy());
        }
    }

    public static ItemStack getResource() {
        ItemStack stack = RESOURCE.get();
        return stack == null ? ItemStack.EMPTY : stack.copy();
    }

    public static void setHeldContainer(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            HELD_CONTAINER.remove();
            return;
        }
        ItemStack copy = stack.copy();
        copy.setCount(1);
        HELD_CONTAINER.set(copy);
    }

    public static ItemStack getHeldContainer() {
        ItemStack stack = HELD_CONTAINER.get();
        return stack == null ? ItemStack.EMPTY : stack.copy();
    }

    public static void clearHeldContainer() {
        HELD_CONTAINER.remove();
    }

    public static void clear() {
        ASPECT.remove();
        RESOURCE.remove();
    }

    public static void beginOutputOperation(IStorageGrid grid, IActionSource source) {
        if (grid == null || source == null) {
            clearOutputOperation();
            return;
        }
        OUTPUT_GRID.set(grid);
        OUTPUT_SOURCE.set(source);
        OUTPUT_RESERVED.remove();
        OUTPUT_COMMITTED.remove();
    }

    public static IStorageGrid getOutputGrid() {
        return OUTPUT_GRID.get();
    }

    public static IActionSource getOutputSource() {
        return OUTPUT_SOURCE.get();
    }

    public static boolean isOutputOperation() {
        return OUTPUT_GRID.get() != null && OUTPUT_SOURCE.get() != null;
    }

    public static boolean isOutputContainerReserved() {
        return Boolean.TRUE.equals(OUTPUT_RESERVED.get());
    }

    public static void markOutputContainerReserved() {
        if (isOutputOperation()) {
            OUTPUT_RESERVED.set(Boolean.TRUE);
        }
    }

    public static boolean isOutputCommitted() {
        return Boolean.TRUE.equals(OUTPUT_COMMITTED.get());
    }

    public static void markOutputCommitted() {
        if (isOutputOperation()) {
            OUTPUT_COMMITTED.set(Boolean.TRUE);
        }
    }

    public static void clearOutputOperation() {
        OUTPUT_GRID.remove();
        OUTPUT_SOURCE.remove();
        OUTPUT_RESERVED.remove();
        OUTPUT_COMMITTED.remove();
    }

}
