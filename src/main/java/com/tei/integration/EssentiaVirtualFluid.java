package com.tei.integration;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

/**
 * Fluid identity used by Arcane Core's virtual essentia integration.
 * TII renders the resources as virtual item stacks, while this Fluid keeps a
 * stable Forge fluid identity for integrations which only need a fluid handle.
 */
public final class EssentiaVirtualFluid {
    public static final String NAME = "thaumic_energistics_interaction_virtual_essentia";

    private static Fluid fluid;

    private EssentiaVirtualFluid() {
    }

    public static void register() {
        fluid = FluidRegistry.getFluid(NAME);
        if (fluid == null) {
            fluid = new Fluid(
                    NAME,
                    new ResourceLocation("minecraft", "blocks/water_still"),
                    new ResourceLocation("minecraft", "blocks/water_flow"));
            fluid.setUnlocalizedName("thaumic_energistics_interaction.virtual_essentia");
            FluidRegistry.registerFluid(fluid);
        }
    }

    public static Fluid get() {
        return fluid != null ? fluid : FluidRegistry.getFluid(NAME);
    }
}


