package com.tei.integration;

import appeng.api.AEApi;
import thaumicenergistics.api.storage.IEssentiaStorageChannel;
import nyonio.terminal_interaction_integration.api.IContainerHandler;
import nyonio.terminal_interaction_integration.api.IPacketType;
import nyonio.terminal_interaction_integration.api.IResourceProvider;
import appeng.api.storage.IStorageChannel;
import appeng.api.storage.data.IAEStack;

public final class EssentiaResourceProvider implements IResourceProvider {
    public static final EssentiaResourceProvider INSTANCE = new EssentiaResourceProvider();

    private EssentiaResourceProvider() {
    }

    @Override
    public String getName() {
        return EssentiaPacketType.NAME;
    }

    @Override
    public IStorageChannel<? extends IAEStack<?>> getStorageChannel() {
        return AEApi.instance().storage().getStorageChannel(IEssentiaStorageChannel.class);
    }

    @Override
    public IPacketType getPacketType() {
        return EssentiaPacketType.INSTANCE;
    }

    @Override
    public IContainerHandler getContainerHandler() {
        return EssentiaContainerHandler.INSTANCE;
    }

    @Override
    public int getPriority() {
        return 100;
    }
}


