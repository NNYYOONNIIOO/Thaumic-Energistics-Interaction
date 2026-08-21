package com.tei.integration;

import thaumcraft.api.aspects.Aspect;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client-side bridge between AE2's ItemRepo and SlotME's display stack.
 *
 * AE2 may expose a zero-sized copy for a virtual item while rebuilding the
 * terminal view. Keep the amount found in the repository so the slot can
 * hand the real value to AE2's native stack-size renderer.
 */
public final class EssentiaDisplayAmounts {
    private static final Map<Aspect, Long> AMOUNTS =
            new ConcurrentHashMap<Aspect, Long>();

    private EssentiaDisplayAmounts() {}

    public static void clear() {
        AMOUNTS.clear();
    }

    public static void set(Aspect aspect, long amount) {
        if (aspect == null) {
            return;
        }
        if (amount > 0L) {
            AMOUNTS.put(aspect, amount);
        } else {
            AMOUNTS.remove(aspect);
        }
    }

    public static long get(Aspect aspect) {
        if (aspect == null) {
            return 0L;
        }
        Long amount = AMOUNTS.get(aspect);
        return amount == null ? 0L : amount;
    }
}


