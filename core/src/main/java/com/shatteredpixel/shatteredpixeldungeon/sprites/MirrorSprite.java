/*
 * Pixel Dungeon
 * Copyright (C) 2012-2015 Oleg Dolya
 *
 * Shattered Pixel Dungeon
 * Copyright (C) 2014-2026 Evan Debenham
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>
 */

package com.shatteredpixel.shatteredpixeldungeon.sprites;

import com.cramdungeon.BackLayer;
import com.cramdungeon.Kitsune;
import com.cramdungeon.Oni;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroClass;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.npcs.MirrorImage;
import com.watabou.noosa.Image;
import com.watabou.noosa.TextureFilm;
import com.watabou.utils.PointF;

public class MirrorSprite extends MobSprite {
	
	private static final int FRAME_WIDTH	= 12;
	private static final int FRAME_HEIGHT	= 15;

	//Cram Dungeon: the Oni's hair and horns, and the Kitsune's tails, as in HeroSprite
	private Image hair;
	private Image tails;
	
	public MirrorSprite() {
		super();
		
		if (Dungeon.hero != null && Dungeon.hero.heroClass == HeroClass.ONI) hair = new Image( Oni.HAIR );
		if (Dungeon.hero != null && Dungeon.hero.heroClass == HeroClass.KITSUNE) tails = new Image( Kitsune.TAILS );
		texture( Dungeon.hero != null ? Dungeon.hero.heroClass.spritesheet() : HeroClass.WARRIOR.spritesheet() );
		updateArmor( 0 );
		idle();
	}
	
	@Override
	public void link( Char ch ) {
		super.link( ch );
		updateArmor();
	}

	@Override
	public void bloodBurstA(PointF from, int damage) {
		//do nothing
	}

	@Override
	public void draw() {
		if (drawSkin()) return;
		if (hair != null && frame != null) {
			drawShadow();
			BackLayer.draw( hair, BackLayer.frame( this ), 0, 0, this, vertices[2] > vertices[6], camera() );
			drawWithoutShadow();
		} else if (tails != null && frame != null && Dungeon.hero != null) {
			drawShadow();
			int[] off = Kitsune.frameOffset( BackLayer.frame( this ) );
			if (off != null) {
				BackLayer.draw( tails, Kitsune.tailCell( Dungeon.hero.tails ), off[0], off[1], this,
						vertices[2] > vertices[6], camera() );
			}
			drawWithoutShadow();
		} else {
			super.draw();
		}
	}

	public void updateArmor(){
		updateArmor( ((MirrorImage)ch).armTier );
	}
	
	public void updateArmor( int tier ) {
		TextureFilm film = new TextureFilm( HeroSprite.tiers(), tier, FRAME_WIDTH, FRAME_HEIGHT );
		
		idle = new Animation( 1, true );
		idle.frames( film, 0, 0, 0, 1, 0, 0, 1, 1 );
		
		run = new Animation( 20, true );
		run.frames( film, 2, 3, 4, 5, 6, 7 );
		
		die = new Animation( 20, false );
		die.frames( film, 0 );
		
		attack = new Animation( 15, false );
		attack.frames( film, 13, 14, 15, 0 );
		
		idle();
	}
}
