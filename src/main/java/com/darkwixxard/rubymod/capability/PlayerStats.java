package com.darkwixxard.rubymod.capability;

import net.minecraft.nbt.CompoundTag;

import java.util.HashMap;
import java.util.Map;

public class PlayerStats implements IPlayerStats {
    private int level = 1;
    private int exp = 0;
    private int skillPoints = 0;
    private final Map<String, Integer> skills = new HashMap<>();


    // --- Level-Kurve: glatt und ausgewogen ansteigend (linear-dominiert, milde Beschleunigung) ---
    // Benötigte XP fürs nächste Level = BASE + (level-1)*LINEAR + (level-1)^2 * QUADRATIC
    // Pro Level steigt der Bedarf gleichmäßig um ~LINEAR + ein kleines, stetig wachsendes Stück (QUADRATIC).
    // Höher = langsameres Leveln; QUADRATIC steuert, wie stark hohe Level zusätzlich anziehen.
    private static final int EXP_BASE = 50;
    private static final int EXP_LINEAR = 30;
    private static final int EXP_QUADRATIC = 2;

    // Anteil des erarbeiteten Fortschritts (Level/Skillpunkte), der beim Tod verloren geht.
    // 0.25 = 25 %. Dadurch verlieren höhere Level proportional mehr. Leicht anpassbar.
    private static final double DEATH_PENALTY_PERCENT = 0.25;

    public PlayerStats() {
        // alle bekannten Skills mit 0 initialisieren
        for (String s : Skills.ALL) {
            skills.put(s, 0);
        }
    }

    @Override
    public int getLevel() {
        return level;
    }
    @Override
    public int getExp() {
        return exp;
    }
    @Override
    public int getSkillPoints() {
        return skillPoints;
    }
    @Override
    public int getSkillLevel(String skill) {
        return skills.getOrDefault(skill, 0);
    }
    @Override
    public int getExpToNext() {
        int l = level - 1; // 0-basiert
        return EXP_BASE + l * EXP_LINEAR + l * l * EXP_QUADRATIC;
    }
    @Override
    public void addExp(int amount) {
        if (amount <= 0) return;
        exp += amount;
        while (exp >= getExpToNext()) {
            exp -= getExpToNext();
            levelUp();
        }
    }
    @Override
    public void levelUp() {
        level++;
        skillPoints += 1; // give one skill point per level
    }
    @Override
    public boolean trySpendSkillPoint(String skill) {
        if (skillPoints <= 0) return false;
        if (!Skills.isValid(skill)) return false;
        skills.put(skill, getSkillLevel(skill) + 1);
        skillPoints--;
        return true;
    }
    @Override
    public void setLevel(int level) {
        this.level = Math.max(1, level);
    }
    @Override
    public void setExp(int exp) {
        this.exp = Math.max(0, exp);
    }
    @Override
    public void setSkillPoints(int skillPoints) {
        this.skillPoints = Math.max(0, skillPoints);
    }
    @Override
    public void setSkillLevel(String skill, int level) {
        if (!Skills.isValid(skill)) return;
        skills.put(skill, Math.max(0, level));
    }
    @Override
    public int resetSkills() {
        int refunded = 0;
        for (String s : Skills.ALL) {
            refunded += skills.getOrDefault(s, 0);
            skills.put(s, 0);
        }
        skillPoints += refunded;
        return refunded;
    }
    @Override
    public void applyDeathPenalty() {
        exp = 0; // aktuellen Level-Fortschritt verlieren
        int earned = level - 1; // bisher erarbeitete Level (= gesamt vergebene Skillpunkte)
        int toLose = (int) Math.round(earned * DEATH_PENALTY_PERCENT);
        for (int i = 0; i < toLose; i++) {
            if (level <= 1 && skillPoints <= 0) {
                break; // nichts mehr zu verlieren
            }
            if (level > 1) {
                level--;
            }
            if (skillPoints > 0) {
                skillPoints--; // erst ungenutzte Punkte abziehen
            } else {
                removeOneSpentPoint(); // sonst vom höchsten verteilten Attribut
            }
        }
    }

    private void removeOneSpentPoint() {
        String highest = null;
        int max = 0;
        for (Map.Entry<String, Integer> e : skills.entrySet()) {
            if (e.getValue() > max) {
                max = e.getValue();
                highest = e.getKey();
            }
        }
        if (highest != null) {
            skills.put(highest, max - 1);
        }
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag nbt = new CompoundTag();
        nbt.putInt("level", level);
        nbt.putInt("exp", exp);
        nbt.putInt("skillPoints", skillPoints);
        CompoundTag s = new CompoundTag();
        for (Map.Entry<String,Integer> e : skills.entrySet()) s.putInt(e.getKey(), e.getValue());
        nbt.put("skills", s);
        return nbt;
    }

    @Override
    public void deserializeNBT(CompoundTag nbt) {
        level = Math.max(1, nbt.getIntOr("level", 1));
        exp = Math.max(0, nbt.getIntOr("exp", 0));
        skillPoints = Math.max(0, nbt.getIntOr("skillPoints", 0));

        // erst alle bekannten Skills auf 0 setzen, dann gespeicherte Werte übernehmen
        skills.clear();
        for (String s : Skills.ALL) {
            skills.put(s, 0);
        }
        CompoundTag skillsTag = nbt.getCompoundOrEmpty("skills");
        for (String key : skillsTag.keySet()) {
            if (Skills.isValid(key)) {
                skills.put(key, Math.max(0, skillsTag.getIntOr(key, 0)));
            }
        }
    }
}
