package com.cramdungeon.kitsune;

/** What a monster's shape lets the Kitsune do. Some monsters have more than one of these. */
enum Power {

    //always on
    /** Monsters notice her later, sleeping ones don't at all. Surprise attacks are stronger. */
    SNEAKY,
    /** Hits make monsters bleed a bit. */
    BLEED,
    DODGE,
    /** The first hit on every monster is stronger. */
    FIRST_HIT,
    /** The weapon reaches a tile further. */
    REACH,
    FLY,
    /** A fly joins her whenever she's hurt. */
    FLIES,
    /** At everything: walking, attacking, dodging. */
    FAST,
    SHELL,
    /** Hits get smaller, big ones the most. */
    SQUISH,
    /** Hits leave acid. */
    ACID,
    /** Hurting her up close hurts. */
    THORNS,
    DRAIN,
    RAGE,
    TOUGH_RAGE,
    FIRE,
    COLD,
    SHOCK,
    CHAOS,
    BLOCK,
    QUICK_BLOCK,
    CHARM,
    /** Hits from afar, but nothing next to her. */
    STING,
    /** Steals more than just the loot: eyesight. */
    BLIND,
    /** Most hits go right through her, but the first that doesn't ends it. */
    GHOSTLY,
    /** Everything she has equipped is one level better. */
    FINE_GEAR,
    /** Monsters drop more, and something extra like with a ring of wealth. */
    LUCKY,
    /** The same, but more. */
    LUCKIER,
    /** Even more. */
    LUCKIEST,
    /** Invisible until she attacks, and again once nobody sees her. */
    INVISIBLE,
    /** Other bees think she's one of them. */
    HIVE,
    /** Flies through the blacksmith's crystals. */
    CRYSTAL,

    //with a button
    STEAL(true),
    LIGHTNING(true),
    CHAIN(true),
    SKELETON(true),
    WRAITH(true),
    WEAKEN(true),
    EXPOSE(true),
    HEX(true),
    WEB(true),
    GAS(true),
    ACID_GAS(true),
    GHOUL(true),
    DARK_BOLT(true),
    TELEPORT(true),
    BEAM(true),
    LEAP(true),
    BEE(true),
    LASER(true);

    /** Needs a tap, see {@link Tricks}. */
    final boolean trick;

    Power() {
        this(false);
    }

    Power(boolean trick) {
        this.trick = trick;
    }
}
