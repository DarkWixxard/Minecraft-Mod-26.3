package com.darkwixxard.rubymod.capability;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;

public class PlayerStatsProvider implements ICapabilitySerializable<CompoundTag> {
    @CapabilityInject(IPlayerStats.class)
    public static Capability<IPlayerStats> PLAYER_STATS = null;

    private final PlayerStats instance = new PlayerStats();
    private final LazyOptional<IPlayerStats> optional = LazyOptional.of(() -> instance);

    public PlayerStatsProvider() {}

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
        if (cap == PLAYER_STATS) {
            return optional.cast();
        }
        return LazyOptional.empty();
    }

    @Override
    public CompoundTag serializedNBT() {
        return instance.serializeNBT();
    }
    @Override
    public void deserializeNBT(CompoundTag nbt) {
        instance,deserializeNBT(nbt);
    }
}
