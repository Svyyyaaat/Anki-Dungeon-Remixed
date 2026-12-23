package com.cramdungeon.oni;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.shatteredpixel.shatteredpixeldungeon.GamesInProgress;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroClass;
import com.watabou.gltextures.SmartTexture;
import com.watabou.gltextures.TextureCache;
import com.watabou.glwrap.Blending;
import com.watabou.glwrap.Quad;
import com.watabou.glwrap.Texture;
import com.watabou.glwrap.Vertexbuffer;
import com.watabou.noosa.Camera;
import com.watabou.noosa.Game;
import com.watabou.noosa.Group;
import com.watabou.noosa.Image;
import com.watabou.noosa.NoosaScript;
import com.watabou.noosa.Visual;
import com.watabou.utils.GameMath;
import com.watabou.utils.Random;

import java.nio.Buffer;
import java.nio.FloatBuffer;

/**
 * The Oni's splash art: a small 3D scene that moves. It has to run on any phone, so nearly
 * everything is in one picture that was rendered in advance, and drawing it costs about as
 * much as the other classes' splash art:
 * <ul>
 * <li>the picture is drawn as a grid, whose points move a little depending on how far away
 * they are, which looks like a swaying camera;</li>
 * <li>the light of the house is a tiny second picture, added only where it is seen;</li>
 * <li>all of the snow is drawn at once.</li>
 * </ul>
 * She and her ball are drawn on top, in whole screen pixels, so they stay sharp. If a phone
 * still can't keep up, the camera and the light stop moving.
 *
 * It covers the plain splash art, which is there until this is loaded, and for good if it
 * can't be loaded.
 */
public class OniScene extends Group {

	private static final String DIR = "splashes/oni/";

	//where things are in the picture, from the scene's 3D camera. 0,0 is its top left, 1 its height
	private static final float FEET_X = 0.5f * 16/9f, FEET_Y = 0.76003f;
	private static final float BALL_X = 0.98359f, BALL_Y = 0.76549f;
	private static final float PIXEL  = 0.0076453f; //one of her pixels
	private static final float FOCUS  = 8.961f;     //how far away she is
	private static final float VIEW   = 0.9123f;    //height of the picture, one unit away
	private static final float PITCH_SIN = 0.1342f, PITCH_COS = 0.9910f, CAMERA_Z = 3.4f;

	//the part of the picture's width that the upright pictures show
	private static final float TALL_PART = 1312/3640f;

	//the picture has this much of the house's light in it, the rest is added
	private static final float MIN_LIGHT = 0.74f;

	//each picture comes in three sizes, as one that is bigger than the screen is slower but not sharper
	private static final String[] SIZES = {"_small.jpg", "_medium.jpg", ".jpg"};
	private static final int[] TALL_SIZES = {1024, 1536, 2048}, WIDE_SIZES = {576, 864, 1152};

	private static final int HER_W = 44, HER_H = 30, HER_FEET_X = 28, HER_FEET_Y = 24;
	private static final int BALL_LEFT = 3 * HER_W, BALL_SIZE = 11;

	//her three views
	private static final int RIGHT = 0, FRONT = 1, LEFT = 2;

	//if most frames take longer than at this many per second, the camera and the light stop moving
	private static final float SLOW = 25;

	//how far the camera goes to each side, and up and down
	private static final float SWAY_X = 0.26f, SWAY_Y = 0.05f;

	private static boolean slow; //this phone can't keep up

	private final Image plain;

	private float px, py, ph; //the picture's place and height on the screen
	private float alpha;
	private float time;

	private float slowFrames; //the part of the last frames that were too slow
	private float moving = slow ? 0 : 1;

	private float light = 1, lightGoal = 1, lightDelay;
	private int view = RIGHT, nextView;
	private float viewDelay = 5;
	private float hop = -1, hopDelay = 9;
	private float breath, breathDelay = 3;

	private volatile Pixmap[] loaded;
	private volatile boolean gone;
	private boolean loading, failed, tall;

	private Grid picture;
	private Snow farSnow, nearSnow;
	private Image her, herWarm, ball, ballWarm;

	public OniScene(Image plain) {
		this.plain = plain;
	}

	/** True once it can be drawn. */
	public boolean ready() {
		return picture != null && !failed;
	}

	/** True if nothing of the plain splash art can be seen, so that it needn't be drawn. */
	public boolean covers() {
		return alpha >= 1 && ready();
	}

	//in the background, as the picture is too big to load it between two frames
	private void load() {
		loading = true;
		tall = Camera.main.width / (float) Camera.main.height < TALL_PART * 16/9f * 0.97f;
		int size = 0;
		while (size < 2 && plain.height() * Camera.main.zoom > 1.1f * (tall ? TALL_SIZES : WIDE_SIZES)[size]) size++;
		String name = DIR + (tall ? "tall" : "wide");
		final String[] files = {name + SIZES[size], name + "_glow.png",
				name + "_depth.png", DIR + "her.png", DIR + "snow.png"};
		Thread t = new Thread("oni scene") {
			@Override
			public void run() {
				Pixmap[] maps = new Pixmap[files.length];
				try {
					for (int i = 0; i < maps.length; i++) maps[i] = new Pixmap(Gdx.files.internal(files[i]));
				} catch (Throwable e) {
					//out of memory or a broken file: the plain picture stays
					dispose(maps);
					Game.reportException(e);
					return;
				}
				synchronized (OniScene.this) {
					if (gone) dispose(maps);
					else loaded = maps;
				}
			}
		};
		t.setDaemon(true);
		t.setPriority(Thread.MIN_PRIORITY);
		t.start();
	}

	private static void dispose(Pixmap[] maps) {
		for (Pixmap m : maps) if (m != null) m.dispose();
	}

	private static SmartTexture texture(Pixmap map, int filter) {
		SmartTexture tx = TextureCache.get(map);
		tx.filter(filter, filter);
		tx.wrap(Texture.CLAMP, Texture.CLAMP);
		return tx;
	}

	private void build() {
		try {
			SmartTexture people = texture(loaded[3], Texture.NEAREST);
			SmartTexture flakes = texture(loaded[4], Texture.LINEAR);

			Grid grid = new Grid(texture(loaded[0], Texture.LINEAR), texture(loaded[1], Texture.LINEAR), loaded[1], loaded[2]);
			add(grid);
			add(farSnow = new Snow(flakes, 34, FOCUS, 15.5f, 0));

			her = new Image(people, 0, 0, HER_W, HER_H);
			herWarm = new Image(people, 0, HER_H, HER_W, HER_H);
			ball = new Image(people, BALL_LEFT, 0, BALL_SIZE, BALL_SIZE);
			ballWarm = new Image(people, BALL_LEFT, BALL_SIZE, BALL_SIZE, BALL_SIZE);
			add(her);
			add(herWarm);
			add(ball);
			add(ballWarm);

			add(nearSnow = new Snow(flakes, 18, 4, FOCUS, 3));
			picture = grid;
		} catch (Throwable e) {
			failed = true;
			Game.reportException(e);
		}
	}

	@Override
	public synchronized void update() {
		if (GamesInProgress.selectedClass != HeroClass.ONI) {
			alpha = 0;
			return;
		}
		if (!loading) load();
		if (loaded != null && picture == null && !failed) build();
		if (!ready()) return;

		float t = Math.min(Game.elapsed, 0.1f);
		time += t;
		alpha = Math.min(1, alpha + 3 * t);

		if (alpha >= 1 && !slow) {
			//frames are counted, not their time: fast phones have a few long ones too,
			//for example after switching between apps
			slowFrames += ((Game.elapsed > 1 / SLOW ? 1 : 0) - slowFrames) * 0.03f;
			slow = slowFrames > 0.7f;
		}
		if (slow) moving = Math.max(0, moving - 0.5f * t);

		//firelight: it mostly glows, and sometimes sinks for a moment
		lightDelay -= t;
		if (lightDelay <= 0) {
			lightDelay = Random.Float(0.25f, 0.8f);
			lightGoal = Random.Float() < 0.08f ? MIN_LIGHT : Random.Float(0.86f, 1f);
		}
		light += (lightGoal - light) * Math.min(1, t * 5);

		//she stands still and looks at her ball, and only now and then to the other side
		viewDelay -= t;
		if (viewDelay <= 0) {
			if (view == FRONT) {
				view = nextView;
				viewDelay = view == RIGHT ? Random.Float(4.5f, 5.5f) : Random.Float(2.5f, 3.5f);
			} else {
				nextView = view == RIGHT ? LEFT : RIGHT;
				view = FRONT;
				viewDelay = 0.22f;
			}
			her.frame(view * HER_W, 0, HER_W, HER_H);
			herWarm.frame(view * HER_W, HER_H, HER_W, HER_H);
		}

		if (hop >= 0) {
			hop += t / 0.8f;
			if (hop >= 1) {
				hop = -1;
				hopDelay = Random.Float(12, 22);
			}
		} else if ((hopDelay -= t) <= 0) {
			hop = 0;
		}

		breathDelay -= t;
		breath += t;
		if (breathDelay <= 0) {
			breathDelay = 6.5f;
			breath = 0;
		}

		farSnow.fall(t);
		nearSnow.fall(t);
	}

	@Override
	public synchronized void draw() {
		if (alpha <= 0 || !ready()) return;

		//only now, as the plain picture moves in landscape
		px = plain.x;
		py = plain.y;
		ph = plain.height();

		//a slow sway of the camera
		float swayX = moving * SWAY_X * (float) Math.sin(time * 0.35f);
		float swayY = moving * SWAY_Y * (float) Math.sin(time * 0.26f + 1);

		//whole screen pixels, so that her squares are all the same size
		float zoom = Camera.main.zoom;
		float p = Math.max(1, Math.round(PIXEL * ph * zoom)) / zoom;

		picture.place(swayX, swayY);

		put(her, herWarm, p, px + FEET_X * ph - HER_FEET_X * p, py + FEET_Y * ph - HER_FEET_Y * p);
		float up = hop < 0 ? 0 : hop < 0.7f ? 4 * arc(hop / 0.7f) : arc((hop - 0.7f) / 0.3f);
		put(ball, ballWarm, p, px + BALL_X * ph - 5.5f * p, py + BALL_Y * ph - (9 + Math.round(up)) * p);

		farSnow.place(swayX);
		nearSnow.place(swayX);
		for (int i = 0; i < 3; i++) {
			//her breath, in whole pixels from her mouth to where she looks
			float age = breath - 0.3f * i;
			int strength = age <= 0 || age >= 2.4f || view == FRONT ? -1 : (int) (3 * (1 - age / 2.4f));
			int side = view == LEFT ? -1 : 1;
			nearSnow.square(i, her.x + (HER_FEET_X + side * (2 + Math.round(age * 2.2f + i))) * p,
					her.y + (16 - Math.round(age * 1.2f + i * 0.5f)) * p, p, strength);
		}
		super.draw();
	}

	private static float arc(float x) {
		return 4 * x * (1 - x);
	}

	private void put(Image cold, Image warm, float scale, float x, float y) {
		cold.scale.set(scale);
		warm.scale.set(scale);
		cold.x = warm.x = align(x);
		cold.y = warm.y = align(y);
		cold.am = alpha;
		//drawn over the cold one: how much of the door's light she gets
		warm.am = alpha * (MIN_LIGHT + moving * (light - MIN_LIGHT));
		cold.rm = cold.gm = cold.bm = warm.rm = warm.gm = warm.bm = plain.rm;
	}

	private static float align(float v) {
		return Math.round(v * Camera.main.zoom) / Camera.main.zoom;
	}

	@Override
	public synchronized void destroy() {
		super.destroy();
		gone = true;
		if (loaded != null) {
			//the picture is big, so it shouldn't stay in memory during the game
			for (Pixmap m : loaded) {
				if (TextureCache.contains(m)) TextureCache.remove(m);
				else m.dispose();
			}
			loaded = null;
		}
	}

	/** Many quads of one texture that are drawn at once. */
	private abstract static class Quads extends Visual {

		protected final float[] v;
		private final FloatBuffer data;
		private Vertexbuffer buffer;

		Quads(int count) {
			super(0, 0, 0, 0);
			v = new float[16 * count];
			data = Quad.createSet(count);
		}

		protected void changed() {
			((Buffer) data).position(0);
			data.put(v);
			if (buffer == null) buffer = new Vertexbuffer(data);
			else buffer.updateVertices(data);
		}

		protected void draw(SmartTexture tx, int count, float bright, float alpha) {
			NoosaScript script = NoosaScript.get();
			tx.bind();
			script.camera(camera());
			script.uModel.valueM4(matrix);
			script.lighting(bright, bright, bright, alpha, 0, 0, 0, 0);
			script.drawQuadSet(buffer, count, 0);
		}

		@Override
		public void destroy() {
			super.destroy();
			if (buffer != null) buffer.delete();
		}
	}

	/** The house and the ground. */
	private class Grid extends Quads {

		private final SmartTexture picture, glow;
		private final int columns, rows;
		private final float[] near; //for each point of the grid, 0 is as far away as she is
		private final int[] cells;  //those with light of the house come first
		private int lit;
		private int used;           //just one big cell if nothing moves

		Grid(SmartTexture picture, SmartTexture glow, Pixmap glowMap, Pixmap depth) {
			super((depth.getWidth() - 1) * (depth.getHeight() - 1));
			this.picture = picture;
			this.glow = glow;
			columns = depth.getWidth() - 1;
			rows = depth.getHeight() - 1;

			near = new float[(columns + 1) * (rows + 1)];
			for (int i = 0; i < near.length; i++) {
				int red = depth.getPixel(i % (columns + 1), i / (columns + 1)) >>> 24;
				near[i] = (red / 255f - 0.5f) * 0.25f;
			}

			cells = new int[columns * rows];
			int dark = cells.length;
			for (int i = 0; i < cells.length; i++) {
				if (isLit(glowMap, i % columns, i / columns)) cells[lit++] = i;
				else cells[--dark] = i;
			}
		}

		private boolean isLit(Pixmap map, int column, int row) {
			int right = Math.min(map.getWidth() - 1, (column + 1) * map.getWidth() / columns + 1);
			int bottom = Math.min(map.getHeight() - 1, (row + 1) * map.getHeight() / rows + 1);
			for (int y = Math.max(0, row * map.getHeight() / rows - 1); y <= bottom; y++) {
				for (int x = Math.max(0, column * map.getWidth() / columns - 1); x <= right; x++) {
					int c = map.getPixel(x, y);
					if ((c >>> 8) != 0) return true;
				}
			}
			return false;
		}

		void place(float swayX, float swayY) {
			float part = tall ? TALL_PART : 1;
			float w = ph * 16/9f * part, left = px + (ph * 16/9f - w) / 2;
			//sideways in parts of the picture's width, up and down in parts of its height
			float du = swayX / VIEW / (16/9f * part), dv = -swayY / VIEW;
			int i = 0;
			if (moving <= 0) {
				if (used == 1 && v[0] == left && v[1] == py && v[4] == left + w && v[9] == py + ph) return;
				used = 1;
				for (int corner = 0; corner < 4; corner++) {
					int c = corner == 1 || corner == 2 ? 1 : 0, r = corner >= 2 ? 1 : 0;
					v[i++] = left + w * c;
					v[i++] = py + ph * r;
					v[i++] = c;
					v[i++] = r;
				}
				changed();
				return;
			}
			used = cells.length;
			for (int cell : cells) {
				int column = cell % columns, row = cell / columns;
				for (int corner = 0; corner < 4; corner++) {
					int c = column + (corner == 1 || corner == 2 ? 1 : 0);
					int r = row + (corner >= 2 ? 1 : 0);
					float n = near[r * (columns + 1) + c];
					v[i++] = left + w * c / columns;
					v[i++] = py + ph * r / rows;
					v[i++] = GameMath.gate(0, c / (float) columns + du * n, 1);
					v[i++] = GameMath.gate(0, r / (float) rows + dv * n, 1);
				}
			}
			changed();
		}

		@Override
		public void draw() {
			super.draw();
			//nothing shines through it, which is less work for the phone
			if (alpha >= 1) Blending.disable();
			draw(picture, used, plain.rm, alpha);
			if (alpha >= 1) Blending.enable();

			float more = moving * (light - MIN_LIGHT);
			if (more > 0.004f) {
				Blending.setLightMode();
				draw(glow, lit, plain.rm, alpha * more);
				Blending.setNormalMode();
			}
		}
	}

	/** Squares near her, bigger and blurry the further they are from the focus. */
	private class Snow extends Quads {

		private final SmartTexture flakes;
		private final int count, extra;
		private final float nearest, farthest;

		//for each flake: its place relative to the camera, and how it falls
		private final float[] cx, cy, z, speed, wind, phase;

		Snow(SmartTexture flakes, int count, float nearest, float farthest, int extra) {
			super(count + extra);
			this.flakes = flakes;
			this.count = count;
			this.extra = extra;
			this.nearest = nearest;
			this.farthest = farthest;
			cx = new float[count];
			cy = new float[count];
			z = new float[count];
			speed = new float[count];
			wind = new float[count];
			phase = new float[count];
			for (int i = 0; i < count; i++) {
				reset(i);
				cy[i] = Random.Float(-0.5f, 0.55f) * VIEW * z[i];
			}
		}

		private void reset(int i) {
			z[i] = nearest * (float) Math.pow(farthest / nearest, Random.Float());
			float w = Math.min(16/9f, Camera.main.width / (float) Camera.main.height) * 1.15f;
			cx[i] = Random.Float(-0.5f, 0.5f) * w * VIEW * z[i];
			cy[i] = 0.54f * VIEW * z[i];
			speed[i] = Random.Float(0.28f, 0.5f);
			wind[i] = Random.Float(0.03f, 0.14f);
			phase[i] = Random.Float(6.28f);
		}

		void fall(float t) {
			for (int i = 0; i < count; i++) {
				cy[i] -= speed[i] * t;
				cx[i] += (wind[i] + 0.10f * (float) Math.sin(time * 0.7f + phase[i])) * t;
				//down to the ground
				if (CAMERA_Z + cy[i] * PITCH_COS - z[i] * PITCH_SIN < 0.2f || cy[i] < -0.55f * VIEW * z[i]) reset(i);
			}
		}

		void place(float swayX) {
			for (int i = 0; i < count; i++) {
				float x = FEET_X + (cx[i] - swayX * (1 - z[i] / FOCUS)) / (VIEW * z[i]);
				float y = 0.5f - cy[i] / (VIEW * z[i]);

				float size = 0.6f / 16f / (VIEW * z[i]);
				float blur = 0.10f * Math.abs(1 / z[i] - 1 / FOCUS);
				boolean sharp = blur < size * 0.7f;
				int strength = sharp || blur < size * 1.5f ? 3 : blur < size * 2.5f ? 2 : 1;
				if (!sharp) size += blur;

				//those in front of the door catch its light
				float dx = (x - FEET_X) / 0.22f, dy = (y - 0.48f) / 0.12f;
				int warm = (int) GameMath.gate(0, 4 * (1.3f - (float) Math.sqrt(dx * dx + dy * dy)), 3);

				//only over the picture, which doesn't fill a wide screen
				if (x < size / 2 || x > 16/9f - size / 2) size = 0;
				quad(i, px + (x - size / 2) * ph, py + (y - size / 2) * ph, size * ph, sharp, strength, warm);
			}
		}

		/** One of the extra squares; a strength of -1 hides it. */
		void square(int i, float x, float y, float size, int strength) {
			quad(count + i, x, y, strength < 0 ? 0 : size, true, Math.max(0, strength), 0);
		}

		//the texture has 4 strengths next to each other, first blurry, then sharp, in 4 rows from cold to warm
		private void quad(int i, float x, float y, float size, boolean sharp, int strength, int warm) {
			x = align(x);
			y = align(y);
			float edge = sharp ? 8 : 0.5f;
			float u1 = (strength * 32 + (sharp ? 128 : 0) + edge) / 256f, u2 = u1 + (32 - 2 * edge) / 256f;
			float v1 = (warm * 32 + edge) / 128f, v2 = v1 + (32 - 2 * edge) / 128f;
			i *= 16;
			v[i]      = x;        v[i + 1]  = y;        v[i + 2]  = u1; v[i + 3]  = v1;
			v[i + 4]  = x + size; v[i + 5]  = y;        v[i + 6]  = u2; v[i + 7]  = v1;
			v[i + 8]  = x + size; v[i + 9]  = y + size; v[i + 10] = u2; v[i + 11] = v2;
			v[i + 12] = x;        v[i + 13] = y + size; v[i + 14] = u1; v[i + 15] = v2;
		}

		@Override
		public void draw() {
			super.draw();
			changed();
			draw(flakes, count + extra, 1, alpha);
		}
	}
}
