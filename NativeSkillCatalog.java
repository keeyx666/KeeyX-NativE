package com.x.keeyx.core;

import java.util.LinkedHashMap;
import java.util.Map;

/** Native skill dictionary and flag map copied from the legacy editor constants. */
public final class NativeSkillCatalog {
    private NativeSkillCatalog() {}
    public static final class Skill {
        public final String key, label;
        public final int flag;
        public final boolean confirmed;
        Skill(String key, String label, int flag, boolean confirmed) {
            this.key=key; this.label=label; this.flag=flag; this.confirmed=confirmed;
        }
    }
    private static final Object[][] DATA = {
        {"oneTouchPass", "One-touch Pass", 82, true},
        {"throughPassing", "Through Passing", 110, true},
        {"interception", "Interception", 111, true},
        {"outsideCurler", "Outside Curler", 85, true},
        {"captaincy", "Captaincy", 95, true},
        {"pinpointCrossing", "Pinpoint Crossing", 84, true},
        {"fightingSpirit", "Fighting Spirit", 97, true},
        {"blocker", "Blocker", 106, true},
        {"firstTimeShot", "First-time Shot", 81, true},
        {"lowLoftedPass", "Low Lofted Pass", 87, true},
        {"weightedPass", "Weighted Pass", 83, true},
        {"slidingTackle", "Sliding Tackle", 113, true},
        {"longRangeShooting", "Long-range Shooting", 109, true},
        {"doubleTouch", "Double Touch", 107, true},
        {"manMarking", "Man Marking", 92, true},
        {"aerialSuperiority", "Aerial Superiority", 112, true},
        {"stepOnSkillControl", "Step-on Skill Control", 102, true},
        {"longRangeDrive", "Long-range Drive", 77, true},
        {"superSub", "Super-sub", 96, true},
        {"trackBack", "Track Back", 93, true},
        {"phenomenalPassing", "Phenomenal Passing", 122, true},
        {"headingSkill", "Heading", 76, true},
        {"incisiveRun", "Incisive Run", -1, false},
        {"longBallExpert", "Long Ball Expert", -1, false},
        {"mazingRun", "Mazing Run", -1, false},
        {"gkHighPunt", "GK High Punt", 129, false},
        {"gkLongThrow", "GK Long Throw", 88, false},
        {"gkLowPunt", "GK Low Punt", 90, false},
        {"gkPenaltySaver", "GK Penalty Saver", 105, false},
        {"gkSpiritRoar", "GK Spirit Roar", 100, false},
        {"accelerationBurst", "Acceleration Burst", 124, false},
        {"acrobaticClear", "Acrobatic Clear", 94, false},
        {"acrobaticFinishing", "Acrobatic Finishing", 79, true},
        {"aerialForte", "Aerial Forte", 123, false},
        {"attackTrigger", "Attack Trigger", -1, false},
        {"blitzCurler", "Blitz Curler", -1, false},
        {"bulletHeader", "Bullet Header", 121, true},
        {"cutBehindTurn", "Cut Behind & Turn", 74, true},
        {"earlyCrosser", "Early Cross", -1, false},
        {"edgedCrossing", "Edged Crossing", 119, false},
        {"flipFlap", "Flip Flap", 71, true},
        {"fortress", "Fortress", 115, true},
        {"gamesmanship", "Gamesmanship", 91, true},
        {"longRangeCurler", "Long-range Curler", 77, true},
        {"longReachTackle", "Long Reach Tackle", -1, false},
        {"longThrow", "Long Throw", 64, false},
        {"lowScreamer", "Low Screamer", 127, false},
        {"magneticFeet", "Magnetic Feet", 130, false},
        {"marseilleTurn", "Marseille Turn", 72, true},
        {"momentumDribbling", "Momentum Dribbling", 66, false},
        {"penaltySpecialist", "Penalty Specialist", 99, true},
        {"phenomenalFinishing", "Phenomenal Finishing", 114, true},
        {"risingShots", "Rising Shot", 104, true},
        {"scissorsFeint", "Scissors Feint", 70, true},
        {"shadowHunt", "Shadow Hunt", 89, false},
        {"trickster", "Trickster", -1, false},
        {"visionaryPass", "Visionary Pass", 118, true},
        {"soleControl", "Sole Control", 102, true},
        {"sombrero", "Sombrero", 73, true},
        {"hellTrick", "Trik Tumit", 80, true},
        {"heelTrick", "Heeltrick", 80, true},
        {"rabona", "Rabona", 86, true},
        {"crossOverTurn", "Crossoverturn", 101, true},
        {"chipShotControl", "Kontrol Tendangan Chip", 108, true}
    };
    private static final Map<String,Skill> BY_KEY = new LinkedHashMap<>();
    static {
        for (Object[] r : DATA) BY_KEY.put((String) r[0], new Skill((String) r[0], (String) r[1], (Integer) r[2], (Boolean) r[3]));
    }
    public static Skill[] all() { return BY_KEY.values().toArray(new Skill[0]); }
    public static Skill get(String key) { return BY_KEY.get(key); }
}
