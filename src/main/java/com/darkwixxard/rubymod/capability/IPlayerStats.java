package com.darkwixxard.rubymod.capability;

import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.capabilities.AutoRegisterCapability;

/**
 * Level-/Skill-Daten eines Spielers. Wird über {@link PlayerStatsProvider} als Capability an jeden Spieler gehängt.
 * {@code @AutoRegisterCapability} sorgt dafür, dass Forge die Capability automatisch registriert.
 */
@AutoRegisterCapability
public interface IPlayerStats {
    int getLevel();
    int getExp();
    int getExpToNext();
    int getSkillPoints();
    int getSkillLevel(String skill);

    void addExp(int amount);
    boolean trySpendSkillPoint(String skill); // true, wenn der Skill erhöht wurde
    void levelUp(); // internes Leveln
    void applyDeathPenalty(); // Todesstrafe: etwas Fortschritt verlieren

    // --- direkte Setter (für Commands / Respec / Client-Sync) ---
    void setLevel(int level);
    void setExp(int exp);
    void setSkillPoints(int points);
    void setSkillLevel(String skill, int level);
    /** Setzt alle Skills auf 0 und gibt die freigewordenen Punkte als Skillpunkte zurück. Liefert die Anzahl erstatteter Punkte. */
    int resetSkills();

    CompoundTag serializeNBT();
    void deserializeNBT(CompoundTag nbt);
}
