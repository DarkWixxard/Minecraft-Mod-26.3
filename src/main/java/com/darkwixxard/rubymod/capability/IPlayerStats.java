package com.darkwixxard.rubymod.capability;


import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

public interface IPlayerStats {
    int getLevel();
    int getExp();
    int getExpToNext();
    int getSkillPoints();
    int getSkillLevel(String skill);

    void addExp(int amount);
    boolean trySpendSkillPoint(String skill); // returns true if leveled
    void levelUp(); // internal leveling
    void applyDeathPenalty(); // Todesstrafe: etwas Fortschritt verlieren

    // --- direkte Setter (für Commands / Respec) ---
    void setLevel(int level);
    void setExp(int exp);
    void setSkillPoints(int Points);
    void setSkillLevel(String skill, int level);
    /** Setzt alle Skills auf 0 und gibt die freigewordenen Punkte als Skillpunkte zurück. Liefert die Anzahl erstatteter Punkte. */
    int resetSkills();

    CompoundTag serializeNBT();
    void deserializeNBT(Tag nbt);

}
