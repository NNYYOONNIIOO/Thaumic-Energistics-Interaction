package com.tei;

import com.tei.config.TEIConfig;
import com.tei.integration.EssentiaVirtualFluid;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;

@Mod(
        modid = TEIMod.MOD_ID,
        name = TEIMod.NAME,
        version = TEIMod.VERSION,
        acceptedMinecraftVersions = "[1.12.2]",
        dependencies = "required-after:thaumcraft;required-after:appliedenergistics2;required-after:thaumicenergistics;required-after:terminal_interaction_integration"
)
public final class TEIMod {
    public static final String MOD_ID = "thaumic_energistics_interaction";
    public static final String MODID = MOD_ID;
    public static final String NAME = "Thaumic Energistics Interaction";
    public static final String VERSION = "1.0.6";

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        TEIConfig.load(event.getSuggestedConfigurationFile());
        EssentiaVirtualFluid.register();
    }
}
