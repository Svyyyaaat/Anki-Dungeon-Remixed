package com.cramdungeon.oni;

import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.melee.Mace;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.melee.MeleeWeapon;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.sprites.ItemSpriteSheet;

/**
 * What the Oni starts with: the hardest hits of tier 1, but they miss a lot. Whoever is
 * stunned by one of her curses can't dodge, so those always land.
 */
public class Kanabo extends MeleeWeapon {

    {
        image = ItemSpriteSheet.KANABO;
        hitSound = Assets.Sounds.HIT_CRUSH;
        hitSoundPitch = 0.9f;

        tier = 1;
        ACC = 0.6f; //40% penalty to accuracy, like a sickle for its tier

        bones = false;
    }

    @Override
    public int max(int lvl) {
        return  Math.round(6.67f*(tier+1)) +    //13 base, up from 10
                lvl*(tier+1);                   //scaling unchanged
    }

    @Override
    public String targetingPrompt() {
        return Messages.get(this, "prompt");
    }

    /** Extra damage of the Duelist's heavy blow, roughly +57% base damage, +100% scaling. */
    private static int blow(int lvl) {
        return 4 + Math.round(1.5f*lvl);
    }

    @Override
    protected void duelistAbility(Hero hero, Integer target) {
        Mace.heavyBlowAbility(hero, target, 1, augment.damageFactor(blow(buffedLvl())), this);
    }

    @Override
    public String abilityInfo() {
        if (levelKnown) {
            int dmgBoost = blow(buffedLvl());
            return Messages.get(this, "ability_desc", augment.damageFactor(min()+dmgBoost), augment.damageFactor(max()+dmgBoost));
        } else {
            return Messages.get(this, "typical_ability_desc", min(0)+blow(0), max(0)+blow(0));
        }
    }

    @Override
    public String upgradeAbilityStat(int level) {
        return augment.damageFactor(min(level)+blow(level)) + "-" + augment.damageFactor(max(level)+blow(level));
    }
}
