package com.tei.integration;

import appeng.api.networking.security.IActionSource;
import com.tei.config.TEIConfig;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import thaumcraft.api.aspects.Aspect;
import thaumcraft.api.aspects.AspectList;
import thaumcraft.api.aspects.IEssentiaContainerItem;
import thaumicenergistics.api.ThEApi;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.Locale;

/** Bridges Thaumcraft essentia containers to TII's amount-only container API. */
public final class EssentiaContainerHandler implements nyonio.terminal_interaction_integration.api.IContainerHandler {
    public static final EssentiaContainerHandler INSTANCE = new EssentiaContainerHandler();

    private static final String[] CAPACITY_METHOD_NAMES = {
            "getMaxCapacity",
            "getCapacity",
            "getEssentiaCapacity",
            "getMaxAmount",
            "getMaxEssentia",
            "getEssentiaMaxAmount"
    };

    private static final String[] CAPACITY_FIELD_NAMES = {
            "maxCapacity",
            "capacity",
            "essentiaCapacity",
            "maxAmount",
            "maxEssentia",
            "essentiaMaxAmount"
    };

    private static final String[] CAPACITY_TAG_NAMES = {
            "Capacity",
            "capacity",
            "MaxCapacity",
            "maxCapacity",
            "MaxAmount",
            "maxAmount",
            "EssentiaCapacity",
            "essentiaCapacity"
    };

    private EssentiaContainerHandler() {
    }

    @Override
    public boolean canHandle(ItemStack container) {
        if (container == null || container.isEmpty()
                || !(container.getItem() instanceof IEssentiaContainerItem)) {
            return false;
        }
        return TEIConfig.isInteractiveItem(container)
                && getAspectTypeCount(container) <= 1;
    }

    @Override
    public long getStoredAmount(ItemStack container) {
        AspectList aspects = getAspects(container);
        long amount = 0;
        int types = 0;
        for (Aspect aspect : aspects.getAspects()) {
            int value = aspects.getAmount(aspect);
            if (aspect != null && value > 0) {
                types++;
                amount = value;
            }
        }
        return types == 1 ? amount : 0;
    }

    @Override
    public long getMaxCapacity(ItemStack container) {
        if (container == null || container.isEmpty()
                || !(container.getItem() instanceof IEssentiaContainerItem)) {
            return 0L;
        }

        long configured = TEIConfig.getContainerCapacity(container);
        if (configured > 0L) {
            return this.limitCapacity(configured, container);
        }

        // Prefer the same capacity map used by Thaumic Energistics' own
        // Essentia terminal. This preserves configured capacities for vanilla,
        // Thaumcraft, and addon containers.
        Map<String, Integer> capacities =
                ThEApi.instance().config().essentiaContainerCapacity();
        long configuredByThaumicEnergistics =
                this.findConfiguredCapacity(container, capacities);
        if (configuredByThaumicEnergistics > 0L) {
            return this.limitCapacity(configuredByThaumicEnergistics, container);
        }

        // IEssentiaContainerItem has no capacity method in the Thaumcraft API.
        // Several addon containers nevertheless expose their limit through a
        // capacity method, field, or NBT value. Resolve those generically
        // rather than identifying addon items one by one.
        long discovered = this.discoverContainerCapacity(container);
        if (discovered > 0L) {
            return this.limitCapacity(discovered, container);
        }

        // Keep unknown configured implementations interactive. If an already
        // filled stack proves a larger limit, never reduce it below its amount.
        return 0L;
    }

    private long limitCapacity(long capacity, ItemStack container) {
        long maximum = TEIConfig.getMaxEssentiaCapacity();
        long limited = Math.min(Math.max(1L, capacity), maximum);
        return Math.max(limited, this.getStoredAmount(container));
    }

    @Override
    public long extract(ItemStack container, long amount, IActionSource source) {
        Aspect aspect = getSingleAspect(container);
        if (aspect == null || amount <= 0) {
            return 0;
        }
        AspectList old = getAspects(container);
        int available = old.getAmount(aspect);
        int moved = (int) Math.min(Math.min(Integer.MAX_VALUE, amount), available);
        if (moved <= 0) {
            return 0;
        }
        EssentiaIntegrationContext.setAspect(aspect);
        setAspects(container, copyWithDelta(old, aspect, -moved));
        return moved;
    }

    @Override
    public long inject(ItemStack container, long amount, IActionSource source) {
        if (EssentiaIntegrationContext.isOutputOperation()
                && !isThaumcraftPhial(container)) {
            return 0;
        }
        if (!canHandle(container) || amount <= 0) {
            return 0;
        }
        Aspect aspect = EssentiaIntegrationContext.getAspect();
        Aspect existing = getSingleAspect(container);
        if (aspect == null) {
            aspect = existing;
        }
        if (aspect == null || (existing != null && existing != aspect)) {
            return 0;
        }
        long capacity = getMaxCapacity(container);
        long available = Math.max(0L, capacity - getStoredAmount(container));
        long movable = Math.min(Math.max(0L, amount), available);
        int moved = (int) Math.min((long) Integer.MAX_VALUE, movable);
        if (moved <= 0) {
            return 0;
        }
        AspectList old = getAspects(container);
        EssentiaIntegrationContext.setAspect(aspect);
        setAspects(container, copyWithDelta(old, aspect, moved));
        if (EssentiaIntegrationContext.isOutputOperation()) {
            EssentiaIntegrationContext.markOutputCommitted();
        }
        return moved;
    }

    @Override
    public String getContainerDisplayName(ItemStack container) {
        return container == null || container.isEmpty() ? "Essentia Container" : container.getDisplayName();
    }

    @Override
    public ItemStack getEmptyContainer() {
        if (EssentiaIntegrationContext.isOutputOperation()) {
            if (!EssentiaIntegrationContext.isOutputContainerReserved()) {
                return ItemStack.EMPTY;
            }
            Item phial = ForgeRegistries.ITEMS.getValue(
                    new ResourceLocation("thaumcraft", "phial"));
            return phial == null ? ItemStack.EMPTY : new ItemStack(phial, 1, 0);
        }
        ItemStack held = EssentiaIntegrationContext.getHeldContainer();
        if (!held.isEmpty() && canHandle(held) && getStoredAmount(held) == 0L) {
            return held;
        }
        for (String selector : TEIConfig.getConfiguredContainerSelectors()) {
            ItemStack candidate = emptyStack(selector);
            if (!candidate.isEmpty()) {
                return candidate;
            }
        }
        for (Item item : ForgeRegistries.ITEMS.getValuesCollection()) {
            if (!(item instanceof IEssentiaContainerItem)) {
                continue;
            }
            ItemStack candidate = new ItemStack(item, 1, 0);
            if (canHandle(candidate) && getStoredAmount(candidate) == 0) {
                return candidate;
            }
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack emptyStack(String id) {
        if (id == null || id.trim().isEmpty() || "*".equals(id.trim())) {
            return ItemStack.EMPTY;
        }
        String selector = id.trim();
        int metadata = 0;
        int separator = Math.max(selector.lastIndexOf('@'), selector.lastIndexOf('#'));
        if (separator < 0) {
            int firstColon = selector.indexOf(':');
            int lastColon = selector.lastIndexOf(':');
            if (firstColon >= 0 && lastColon > firstColon) {
                separator = lastColon;
            }
        }
        if (separator > 0 && separator < selector.length() - 1) {
            try {
                metadata = Integer.parseInt(selector.substring(separator + 1));
                selector = selector.substring(0, separator);
            } catch (NumberFormatException ignored) {
                return ItemStack.EMPTY;
            }
        }
        Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(selector));
        if (item == null) {
            return ItemStack.EMPTY;
        }
        ItemStack candidate = new ItemStack(item, 1, metadata);
        return canBeEmpty(candidate) ? candidate : ItemStack.EMPTY;
    }

    private long findConfiguredCapacity(
            ItemStack container, Map<String, Integer> capacities) {
        if (capacities == null || capacities.isEmpty()
                || container.getItem().getRegistryName() == null) {
            return 0L;
        }

        String id = container.getItem().getRegistryName().toString();
        String metadata = Integer.toString(container.getMetadata());
        String[] keys = {id, id + ":" + metadata, id + ":0",
                id + "@" + metadata, id + "#" + metadata};

        for (String key : keys) {
            Integer value = capacities.get(key);
            if (value != null && value > 0) {
                return value.longValue();
            }
        }

        for (Map.Entry<String, Integer> entry : capacities.entrySet()) {
            String key = entry.getKey();
            Integer value = entry.getValue();
            if (key == null || value == null || value <= 0) {
                continue;
            }
            String normalized = key.replace('@', ':').replace('#', ':');
            if (normalized.equalsIgnoreCase(id)
                    || normalized.equalsIgnoreCase(id + ":" + metadata)
                    || normalized.equalsIgnoreCase(id + ":0")) {
                return value.longValue();
            }
        }
        return 0L;
    }

    private long discoverContainerCapacity(ItemStack container) {
        long fromTag = this.readCapacityFromTag(container);
        if (fromTag > 0L) {
            return fromTag;
        }

        Object item = container.getItem();
        Class<?> type = item.getClass();
        while (type != null) {
            for (Method method : type.getDeclaredMethods()) {
                if (!this.isCapacityMethod(method.getName())) {
                    continue;
                }
                Object value = this.invokeCapacityMethod(method, item, container);
                long capacity = this.asCapacity(value);
                if (capacity > 0L) {
                    return capacity;
                }
            }
            type = type.getSuperclass();
        }

        type = item.getClass();
        while (type != null) {
            for (Field field : type.getDeclaredFields()) {
                if (!this.isCapacityField(field.getName())) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    Object value = field.get(Modifier.isStatic(field.getModifiers())
                            ? null : item);
                    long capacity = this.asCapacity(value);
                    if (capacity > 0L) {
                        return capacity;
                    }
                } catch (ReflectiveOperationException | SecurityException ignored) {
                    // An addon may hide its implementation; try the next form.
                }
            }
            type = type.getSuperclass();
        }

        // A number of addon containers do not expose a named capacity
        // member, but their setAspects implementation clamps the requested
        // amount to the real container limit. Probe a copy so this remains
        // generic and never changes the held stack.
        long probed = this.probeContainerCapacity(container);
        return probed > 0L ? probed : 0L;
    }

    private long readCapacityFromTag(ItemStack container) {
        if (!container.hasTagCompound()) {
            return 0L;
        }
        net.minecraft.nbt.NBTTagCompound tag = container.getTagCompound();
        for (String name : CAPACITY_TAG_NAMES) {
            if (tag.hasKey(name, 3)) {
                long capacity = tag.getInteger(name);
                if (capacity > 0L) {
                    return capacity;
                }
            }
            if (tag.hasKey(name, 4)) {
                long capacity = tag.getLong(name);
                if (capacity > 0L) {
                    return capacity;
                }
            }
        }

        for (String name : tag.getKeySet()) {
            String lower = name.toLowerCase(Locale.ROOT);
            if (!lower.contains("capacity")
                    && !lower.contains("maxessentia")
                    && !lower.contains("maxamount")) {
                continue;
            }
            if (tag.hasKey(name, 3)) {
                long capacity = tag.getInteger(name);
                if (capacity > 0L) {
                    return capacity;
                }
            }
            if (tag.hasKey(name, 4)) {
                long capacity = tag.getLong(name);
                if (capacity > 0L) {
                    return capacity;
                }
            }
        }
        return 0L;
    }

    private long probeContainerCapacity(ItemStack container) {
        Aspect aspect = getSingleAspect(container);
        if (aspect == null) {
            aspect = EssentiaIntegrationContext.getAspect();
        }
        if (aspect == null) {
            aspect = Aspect.WATER;
        }

        long knownGood = 0L;
        long request = Math.min(
                Math.max(1L, TEIConfig.getContainerCapacity(container)),
                TEIConfig.getMaxEssentiaCapacity());
        request = Math.max(1L, request);
        while (true) {
            long observed = this.probeAmount(container, aspect, request);
            if (observed <= 0L) {
                return 0L;
            }
            if (observed < request) {
                long low = knownGood;
                long high = request;
                while (low + 1L < high) {
                    long middle = low + (high - low) / 2L;
                    long middleObserved =
                            this.probeAmount(container, aspect, middle);
                    if (middleObserved >= middle) {
                        low = middle;
                    } else {
                        high = middle;
                    }
                }
                long capped = this.probeAmount(container, aspect, high);
                return capped > 0L && capped < high ? capped : low;
            }

            knownGood = request;
            if (request == Integer.MAX_VALUE) {
                return 0L;
            }
            request = Math.min((long) Integer.MAX_VALUE, request * 2L);
        }
    }

    private long probeAmount(ItemStack container, Aspect aspect, long requested) {
        if (requested <= 0L || requested > Integer.MAX_VALUE) {
            return 0L;
        }
        try {
            ItemStack copy = container.copy();
            IEssentiaContainerItem item =
                    (IEssentiaContainerItem) copy.getItem();
            item.setAspects(copy,
                    new AspectList().add(aspect, (int) requested));
            AspectList result = item.getAspects(copy);
            return result == null ? 0L : Math.max(0L, result.getAmount(aspect));
        } catch (RuntimeException ignored) {
            return 0L;
        }
    }

    private Object invokeCapacityMethod(Method method, Object item, ItemStack container) {
        Class<?>[] parameters = method.getParameterTypes();
        Object[] arguments;
        if (parameters.length == 0) {
            arguments = new Object[0];
        } else if (parameters.length == 1
                && parameters[0] == ItemStack.class) {
            arguments = new Object[] {container};
        } else if (parameters.length == 1
                && parameters[0] == Aspect.class) {
            Aspect aspect = EssentiaIntegrationContext.getAspect();
            arguments = new Object[] {aspect == null ? Aspect.WATER : aspect};
        } else if (parameters.length == 2
                && parameters[0] == ItemStack.class
                && parameters[1] == Aspect.class) {
            Aspect aspect = EssentiaIntegrationContext.getAspect();
            arguments = new Object[] {container, aspect == null ? Aspect.WATER : aspect};
        } else {
            return null;
        }

        try {
            method.setAccessible(true);
            return method.invoke(Modifier.isStatic(method.getModifiers()) ? null : item,
                    arguments);
        } catch (ReflectiveOperationException | SecurityException ignored) {
            return null;
        }
    }

    private boolean isCapacityMethod(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        for (String candidate : CAPACITY_METHOD_NAMES) {
            if (candidate.toLowerCase(Locale.ROOT).equals(lower)) {
                return true;
            }
        }
        return lower.contains("capacity")
                || lower.contains("maxessentia")
                || lower.contains("maxamount")
                || lower.equals("getmax");
    }

    private boolean isCapacityField(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        for (String candidate : CAPACITY_FIELD_NAMES) {
            if (candidate.toLowerCase(Locale.ROOT).equals(lower)) {
                return true;
            }
        }
        return lower.equals("max")
                || lower.contains("capacity")
                || lower.contains("maxessentia")
                || lower.contains("maxamount");
    }

    private long asCapacity(Object value) {
        if (!(value instanceof Number)) {
            return 0L;
        }
        long capacity = ((Number) value).longValue();
        return capacity > 0L && capacity <= Integer.MAX_VALUE ? capacity : 0L;
    }

    private static boolean canBeEmpty(ItemStack stack) {
        return INSTANCE.canHandle(stack) && INSTANCE.getStoredAmount(stack) == 0;
    }

    private static AspectList getAspects(ItemStack stack) {
        if (stack == null || stack.isEmpty()
                || !(stack.getItem() instanceof IEssentiaContainerItem)) {
            return new AspectList();
        }
        AspectList result = ((IEssentiaContainerItem) stack.getItem()).getAspects(stack);
        return result == null ? new AspectList() : result;
    }

    private static Aspect getSingleAspect(ItemStack stack) {
        AspectList aspects = getAspects(stack);
        Aspect found = null;
        int typeCount = 0;
        for (Aspect aspect : aspects.getAspects()) {
            if (aspect != null && aspects.getAmount(aspect) > 0) {
                found = aspect;
                typeCount++;
            }
        }
        return typeCount == 1 ? found : null;
    }

    private static int getAspectTypeCount(ItemStack stack) {
        int count = 0;
        AspectList aspects = getAspects(stack);
        for (Aspect aspect : aspects.getAspects()) {
            if (aspect != null && aspects.getAmount(aspect) > 0) {
                count++;
            }
        }
        return count;
    }

    private static void setAspects(ItemStack stack, AspectList aspects) {
        AspectList safeAspects = aspects == null ? new AspectList() : aspects;
        ((IEssentiaContainerItem) stack.getItem()).setAspects(stack, safeAspects);

        // Thaumcraft phials use metadata 0 for an empty glass ampoule and
        // metadata 1 for a filled essentia phial. The IEssentiaContainerItem
        // API only changes the Aspects tag, so update the item variant here as
        // well and remove the empty Aspects tag when the phial is drained.
        if (isThaumcraftPhial(stack)) {
            stack.setItemDamage(safeAspects.visSize() > 0 ? 1 : 0);
        }
        if (safeAspects.visSize() <= 0 && stack.hasTagCompound()) {
            net.minecraft.nbt.NBTTagCompound tag = stack.getTagCompound();
            tag.removeTag("Aspects");
            if (tag.getKeySet().isEmpty()) {
                stack.setTagCompound(null);
            }
        }
    }

    private static boolean isThaumcraftPhial(ItemStack stack) {
        ResourceLocation name = stack.getItem().getRegistryName();
        return name != null && "thaumcraft:phial".equals(name.toString());
    }

    private static AspectList copyWithDelta(AspectList old, Aspect target, int delta) {
        AspectList result = new AspectList();
        for (Aspect aspect : old.getAspects()) {
            int amount = old.getAmount(aspect);
            if (aspect == target) {
                amount += delta;
            }
            if (amount > 0) {
                result.add(aspect, amount);
            }
        }
        if (delta > 0 && old.getAmount(target) <= 0) {
            result.add(target, delta);
        }
        return result;
    }
}
