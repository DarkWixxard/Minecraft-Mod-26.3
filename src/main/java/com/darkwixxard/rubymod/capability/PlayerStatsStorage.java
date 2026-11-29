package com.darkwixxard.rubymod.capability;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.osgi.resource.Capability;

public class PlayerStatsStorage  implements Capability.IStorage<IPlayerStats> {
    @Override
    public CompoundTag writeTAG(Capability<IPlayerStats> capability, IPlayerStats instance, net.minecraft.util.Direction side) {
        return instance.serializeNBT();
    }
    public void readTAG(Capability<IPlayerStats> capability, IPlayerStats instance, net.minecraft.util.Direction side, CompoundTag Tag) {
        instance.deserializeNBT(Tag nbt);
    }
}
