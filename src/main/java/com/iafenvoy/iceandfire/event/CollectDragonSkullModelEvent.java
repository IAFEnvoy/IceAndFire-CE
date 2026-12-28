package com.iafenvoy.iceandfire.event;

import com.iafenvoy.iceandfire.data.DragonType;
import com.iafenvoy.iceandfire.entity.DragonBaseEntity;
import com.iafenvoy.uranus.client.model.ITabulaModelAnimator;
import com.iafenvoy.uranus.util.function.MemorizeSupplier;
import com.mojang.datafixers.util.Pair;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.Event;

import java.util.Map;
import java.util.function.BiConsumer;

public class CollectDragonSkullModelEvent extends Event {
    private final BiConsumer<DragonType, ResourceLocation> register;
    private final Map<DragonType, Pair<ResourceLocation, MemorizeSupplier<ITabulaModelAnimator<? extends DragonBaseEntity>>>> models;

    public CollectDragonSkullModelEvent(Map<DragonType, Pair<ResourceLocation, MemorizeSupplier<ITabulaModelAnimator<? extends DragonBaseEntity>>>> models) {
        this.models = models;
        this.register = (type, id) -> models.put(type, Pair.of(id, new MemorizeSupplier<>(() -> null)));
    }

    public CollectDragonSkullModelEvent(BiConsumer<DragonType, ResourceLocation> register) {
        this.models = null;
        this.register = register;
    }

    public void register(DragonType type, ResourceLocation modelId) {
        this.register.accept(type, modelId);
    }

    public void register(DragonType type, ResourceLocation modelId, MemorizeSupplier<ITabulaModelAnimator<? extends DragonBaseEntity>> animator) {
        if (this.models != null) this.models.put(type, Pair.of(modelId, animator));
        else this.register(type, modelId);
    }
}
