package com.shatteredpixel.shatteredpixeldungeon.sprites;

import com.watabou.gltextures.SmartTexture;
import com.watabou.noosa.Image;
import com.watabou.utils.RectF;

/**
 * Cram Dungeon: how someone looks while they're something else. It moves like the sprite it was
 * made from, but whoever wears it still does everything else: walking, falling, burning and so on.
 */
public class Skin extends CharSprite {

	//space around the original frame in each cell of the sheet
	private final int left;
	private final int top;
	private final int bodyWidth;
	private final int bodyHeight;

	private final int cellWidth;
	private final int cellHeight;

	//the top of its head in each cell, in the original frame
	private int[][] heads;

	private boolean idleNext;

	/**
	 * @param sheet  has a cell for each frame of the model, at the same place in the grid
	 * @param model  only used for its animations, must not be in a scene
	 * @param left   where the model's own frame starts in a cell
	 */
	public Skin( SmartTexture sheet, CharSprite model, int cellWidth, int cellHeight, int left, int top ) {
		super();
		listener = null;

		this.left = left;
		this.top = top;
		this.cellWidth = cellWidth;
		this.cellHeight = cellHeight;
		RectF first = model.idle.frames[0];
		bodyWidth = Math.round( first.width() * model.texture.width );
		bodyHeight = Math.round( first.height() * model.texture.height );

		texture( sheet );
		perspectiveRaise = model.perspectiveRaise;
		shadowWidth = model.shadowWidth;
		shadowHeight = model.shadowHeight;
		shadowOffset = model.shadowOffset;
		renderShadow = true;

		idle = convert( model.idle, model, cellWidth, cellHeight );
		run = convert( model.run, model, cellWidth, cellHeight );
		attack = convert( model.attack, model, cellWidth, cellHeight );
		zap = convert( model.zap, model, cellWidth, cellHeight );
		operate = convert( model.operate, model, cellWidth, cellHeight );
		if (attack == null) attack = zap;
		if (zap == null) zap = attack;
		play( idle );
	}

	private Animation convert( Animation anim, CharSprite model, int cellWidth, int cellHeight ) {
		if (anim == null) return null;
		RectF[] frames = new RectF[anim.frames.length];
		for (int i = 0; i < frames.length; i++) {
			int col = Math.round( anim.frames[i].left * model.texture.width / bodyWidth );
			int row = Math.round( anim.frames[i].top * model.texture.height / bodyHeight );
			frames[i] = texture.uvRectBySize( col * cellWidth, row * cellHeight, cellWidth, cellHeight );
		}
		Animation converted = new Animation( 1, anim.looped ).frames( frames );
		converted.delay = anim.delay;
		return converted;
	}

	/** Its first picture. */
	public Image icon() {
		Image icon = new Image( texture );
		icon.frame( idle.frames[0] );
		return icon;
	}

	public void heads( int[][] heads ) {
		this.heads = heads;
	}

	/** In the picture it shows now. */
	private int[] head() {
		RectF now = frame();
		int col = Math.round( now.left * texture.width / cellWidth );
		int row = Math.round( now.top * texture.height / cellHeight );
		return heads[Math.min( col + row * (texture.width / cellWidth), heads.length - 1 )];
	}

	/**
	 * Puts a small picture over the head, where {@link #drawAs} is going to draw this.
	 *
	 * @return if there's room for it: someone asleep has their Zs there
	 */
	public boolean putOver( Image picture, CharSprite host ) {
		if (host.sleeping) return false;
		int[] head = head();
		int column = host.flipHorizontal ? bodyWidth - 1 - head[0] : head[0];
		float dx = (host.width - bodyWidth) / 2f + column - (picture.width - 1) / 2f;
		float dy = host.height - bodyHeight + head[1] - 1 - picture.height;
		picture.scale.set( host.scale );
		picture.x = host.x + host.origin.x + (dx - host.origin.x) * host.scale.x;
		picture.y = host.y + host.origin.y + (dy - host.origin.y) * host.scale.y
				+ (host.perspectiveRaise - perspectiveRaise) * 16;
		//they lean into a blow, and hop when they walk
		picture.x += host.poise().x;
		picture.y += host.poise().y - host.poise().up;
		return true;
	}

	/** Whoever wears this just started to do something. */
	void follow( CharSprite host, Animation anim ) {
		idleNext = false;
		if (anim == host.attack) {
			play( attack );
		} else if (anim == host.zap) {
			play( zap );
		} else if (anim == host.operate && operate != null) {
			play( operate );
		} else if (anim == host.run || host.isMoving) {
			play( run );
		} else if (curAnim != null && !curAnim.looped && !finished) {
			//monsters take their time with some things
			idleNext = true;
		} else {
			play( idle );
		}
	}

	void updateWith( CharSprite host ) {
		if (host.paused) return;
		updateAnimation();
		if (idleNext && finished) {
			idleNext = false;
			play( idle );
		}
	}

	/** Draws this right where {@code host} is, with both feet in the same place. */
	void drawAs( CharSprite host ) {
		if (flipHorizontal != host.flipHorizontal) {
			flipHorizontal = host.flipHorizontal;
			frame( frame );
		}
		float feetX = bodyCenter() - host.width / 2f;
		float feetY = top + bodyHeight - host.height;
		scale.set( host.scale );
		origin.set( host.origin.x + feetX, host.origin.y + feetY );
		angle = host.angle;
		x = host.x - feetX;
		y = host.y - feetY + (host.perspectiveRaise - perspectiveRaise) * 16;

		shadowOffset = host.shadowOffset;
		renderShadow = host.renderShadow;

		rm = host.rm;
		gm = host.gm;
		bm = host.bm;
		am = host.am;
		ra = host.ra;
		ga = host.ga;
		ba = host.ba;
		aa = host.aa;
		camera = host.camera();
		poise = host.poise;
		draw();
	}

	private float bodyCenter() {
		return (flipHorizontal ? width - left - bodyWidth : left) + bodyWidth / 2f;
	}

	@Override
	protected float shadowCenter() {
		return bodyCenter();
	}
}
