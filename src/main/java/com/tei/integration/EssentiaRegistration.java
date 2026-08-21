package com.tei.integration;

import com.tei.TEIMod;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import nyonio.terminal_interaction_integration.api.ResourceRegistrationEvent;

/** Registers the provider when TII publishes its one-time registration event. */
@Mod.EventBusSubscriber(modid = TEIMod.MOD_ID)
public final class EssentiaRegistration {
    private EssentiaRegistration() {
    }

    @SubscribeEvent
    public static void register(ResourceRegistrationEvent event) {
        event.register(EssentiaResourceProvider.INSTANCE);
    }
}


