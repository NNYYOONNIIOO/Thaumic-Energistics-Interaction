package com.tei.config;

import net.minecraft.item.ItemStack;
import net.minecraftforge.common.config.Configuration;

import java.io.File;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Forge configuration for TEI's container interaction rules. */
public final class TEIConfig {
    private static final String CATEGORY_GENERAL = "general";
    private static final String CATEGORY_CAPACITIES = "capacities";

    private static final int DEFAULT_MAX_ESSENTIA_CAPACITY = Integer.MAX_VALUE;

    /* Format: registry_name[ @metadata ]=capacity. The entries also define
     * which IEssentiaContainerItem implementations may interact with TII. */
    private static final String[] DEFAULT_CONTAINER_CAPACITIES = {
            "thaumcraft:phial=10",
            "thaumcraft:jar_normal=250",
            "thaumadditions:jar_brass=275",
            "thaumadditions:jar_thaumium=350",
            "thaumadditions:jar_eldritch=500",
            "thaumadditions:jar_mithrillium=1000",
            "thaumadditions:jar_adaminite=2000",
            "thaumadditions:jar_mithminite=4000"
    };

    private static volatile Map<String, Long> containerCapacities = Collections.emptyMap();
    private static volatile int maxEssentiaCapacity = DEFAULT_MAX_ESSENTIA_CAPACITY;

    private TEIConfig() {
    }

    public static synchronized void load(File file) {
        Configuration configuration = new Configuration(file);
        // Remove properties from the pre-configuration format when an old
        // config file is upgraded. The capacity list is now the allowlist.
        configuration.getCategory(CATEGORY_GENERAL).remove("interactiveItems");
        configuration.getCategory(CATEGORY_GENERAL).remove("fallbackEssentiaCapacity");
        maxEssentiaCapacity = configuration.getInt(
                "maxEssentiaCapacity",
                CATEGORY_GENERAL,
                DEFAULT_MAX_ESSENTIA_CAPACITY,
                1,
                Integer.MAX_VALUE,
                "Hard upper limit for one container. Integer.MAX_VALUE disables the extra limit.");
        String[] configuredCapacities = configuration.getStringList(
        "containerCapacities",
        CATEGORY_CAPACITIES,
        DEFAULT_CONTAINER_CAPACITIES,
                "Interactive container entries and capacities. Format: registry_name[ @metadata ]=capacity.");

        containerCapacities = parseCapacities(configuredCapacities);

        if (configuration.hasChanged()) {
            configuration.save();
        }
    }

    public static boolean isInteractiveItem(ItemStack stack) {
        if (stack == null || stack.isEmpty() || stack.getItem().getRegistryName() == null) {
            return false;
        }

        return getContainerCapacity(stack) > 0L;
    }

    public static String[] getConfiguredContainerSelectors() {
        Set<String> selectors = containerCapacities.keySet();
        return selectors.toArray(new String[selectors.size()]);
    }

    public static long getContainerCapacity(ItemStack stack) {
        if (stack == null || stack.isEmpty() || stack.getItem().getRegistryName() == null) {
            return 0L;
        }

        String id = stack.getItem().getRegistryName().toString().toLowerCase(Locale.ROOT);
        String metadata = Integer.toString(stack.getMetadata());
        Map<String, Long> capacities = containerCapacities;
        String[] keys = {
                id + "@" + metadata,
                id + "#" + metadata,
                id + ":" + metadata,
                id
        };
        for (String key : keys) {
            Long capacity = capacities.get(key);
            if (capacity != null && capacity.longValue() > 0L) {
                return capacity.longValue();
            }
        }
        return 0L;
    }

    public static long getMaxEssentiaCapacity() {
        return maxEssentiaCapacity;
    }

    private static Map<String, Long> parseCapacities(String[] values) {
        Map<String, Long> result = new LinkedHashMap<String, Long>();
        if (values != null) {
            for (String value : values) {
                if (value == null) {
                    continue;
                }
                int separator = value.lastIndexOf('=');
                if (separator <= 0 || separator == value.length() - 1) {
                    continue;
                }
                String selector = value.substring(0, separator).trim()
                        .toLowerCase(Locale.ROOT);
                try {
                    long capacity = Long.parseLong(value.substring(separator + 1).trim());
                    if (!selector.isEmpty() && capacity > 0L
                            && capacity <= Integer.MAX_VALUE) {
                        result.put(selector, capacity);
                    }
                } catch (NumberFormatException ignored) {
                    // Ignore malformed optional overrides and keep the other entries.
                }
            }
        }
        return Collections.unmodifiableMap(result);
    }
}
