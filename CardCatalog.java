package com.x.keeyx.core;

import java.util.LinkedHashMap;
import java.util.Map;

/** Small card metadata catalog embedded in the original source. */
public final class CardCatalog {
    private CardCatalog() {}
    public static final class Card {
        public final String cardId, name, label;
        public final int nationalityId, primarySkillSlot, secondarySkillSlot, position, height, weight;
        public final String[] skills;
        Card(String cardId, String name, String label, int nationalityId, int primarySkillSlot,
             int secondarySkillSlot, int position, int height, int weight, String[] skills) {
            this.cardId=cardId; this.name=name; this.label=label; this.nationalityId=nationalityId;
            this.primarySkillSlot=primarySkillSlot; this.secondarySkillSlot=secondarySkillSlot;
            this.position=position; this.height=height; this.weight=weight; this.skills=skills;
        }
    }
    private static final Object[][] DATA = {
        {"89138556575063", "Lionel Messi", "Big Time Argentina 15 Jul '26", 144, 13, 0, 11, 170, 67, new String[]{"Double Touch", "Momentum Dribbling", "Magnetic Feet", "Long-range Curler", "First-time Shot", "One-touch Pass", "Through Passing", "Pinpoint Crossing", "Edged Crossing", "Captaincy"}},
        {"105879802223959", "Lionel Messi", "Highlight World Player of the Year 2026", 144, 5, 26, 11, -1, -1, new String[]{"Double Touch", "Long-range Curler", "Chip Shot Control", "Dipping Shot", "Long-range Shooting", "First-time Shot", "One-touch Pass", "Through Passing", "Penalty Specialist", "Captaincy"}},
        {"89135066911146", "Cristiano Ronaldo", "Big Time 8 Jun '25", 228, 1, 0, 12, -1, -1, new String[]{"Heading", "Bullet Header", "Long-range Curler", "Long-range Shooting", "Acrobatic Finishing", "First-time Shot", "Phenomenal Finishing", "Aerial Superiority", "Captaincy", "Fighting Spirit"}},
        {"89138556701095", "Erling Haaland", "Big Time Norway 5 Jul '26", 226, 3, 0, 12, -1, -1, new String[]{"Heading", "Bullet Header", "Long-range Curler", "Dipping Shot", "Long-range Shooting", "First-time Shot", "Phenomenal Finishing", "Track Back", "Aerial Superiority", "Fighting Spirit"}},
        {"89133993205152", "Neymar Jr", "Big Time 11 Jan '15", 146, 4, 0, -1, -1, -1, new String[]{"Scissors Feint", "Double Touch", "Flip Flap", "Cut Behind & Turn", "Sole Control", "Acceleration Burst", "Long-range Curler", "First-time Shot", "Through Passing", "Gamesmanship"}},
        {"44379", "Kevin De Bruyne", "Standard", 197, 14, 0, -1, -1, -1, new String[]{"Cut Behind & Turn", "Sole Control", "Long-range Shooting", "One-touch Pass", "Through Passing", "Weighted Pass", "Pinpoint Crossing", "Outside Curler", "Low Lofted Pass", "Captaincy"}},
        {"114662", "Alessandro Bastoni", "Standard", 215, 10, 0, -1, -1, -1, new String[]{"One-touch Pass", "Weighted Pass", "Low Lofted Pass", "Man Marking", "Interception", "Blocker", "Aerial Superiority", "Sliding Tackle", "Fighting Spirit"}},
        {"105702366427817", "John Stones", "Highlight Continental Tournaments '24", 204, 15, 0, -1, -1, -1, new String[]{"Weighted Pass", "Low Lofted Pass", "Interception", "Sliding Tackle"}},
        {"161548", "Fermín López", "Standard", 236, 6, 0, -1, -1, -1, new String[]{"Scissors Feint", "Cut Behind & Turn", "Sole Control", "Rising Shot", "Long-range Shooting", "Heel Trick", "First-time Shot", "Through Passing", "Track Back", "Fighting Spirit"}}
    };
    private static final Map<String,Card> BY_CARD = new LinkedHashMap<>();
    static {
        for (Object[] r : DATA) BY_CARD.put((String)r[0], new Card((String)r[0], (String)r[1], (String)r[2],
                (Integer)r[3], (Integer)r[4], (Integer)r[5], (Integer)r[6], (Integer)r[7], (Integer)r[8], (String[])r[9]));
    }
    public static Card get(String cardId) { return BY_CARD.get(cardId); }
    public static Card[] all() { return BY_CARD.values().toArray(new Card[0]); }
}
