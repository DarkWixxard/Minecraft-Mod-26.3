package com.darkwixxard.rubymod.capability;

public final class Skills {

    public static final String STRENGTH = "strength";
    public static final String DEXTERITY = "dexterity";
    public static final String INTELLIGENCE = "intelligence";
    public static final String ENDURANCE = "endurance";
    public static final String SPEED = "speed";
    public static final String MINING = "mining";
    public static final String LUCK = "luck";
    public static final String MAGIC = "magic";

    public static final String[] ALL = {
            STRENGTH,  DEXTERITY, INTELLIGENCE, ENDURANCE, SPEED, MINING, LUCK, MAGIC
    };

    private  Skills() {}

    public static boolean isValid(String id) {
        for (String s : ALL) {
            if (s.equals(id)) {
                return true;
            }
        }
        return false;
    }
}
