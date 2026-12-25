package com.cramdungeon;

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
import com.watabou.noosa.Gizmo;
import com.watabou.noosa.Group;
import com.watabou.noosa.Image;
import com.watabou.noosa.NoosaScript;
import com.watabou.noosa.Visual;
import com.watabou.utils.GameMath;
import com.watabou.utils.Random;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;

/**
 * The splash art of the hero select screen: a small 3D scene that moves, one for each class.
 * It has to run on any phone, so it was rendered in advance, and is drawn in a few big steps:
 * <ul>
 * <li>the picture has everything that stays where it is. It is drawn as a grid, whose points
 * move a little depending on how far away they are, which looks like a swaying camera;</li>
 * <li>the light that changes is a tiny second picture, added only where it is seen, and
 * so are beams of light, which stay straight;</li>
 * <li>what moves was cut out: plants sway in the wind, books float. All of it is drawn at
 * once from a second picture, and the graphics chip moves it (see {@link WindScript});</li>
 * <li>the Mage's fire is made of squares that change their color, and the things in front of
 * it are drawn once more. Torches and candles are small pictures that take turns;</li>
 * <li>everything in the air (snow, embers, leaves, dust) is drawn at once.</li>
 * </ul>
 * While no hero is selected it shows the way down into the dungeon. Nobody is there, but the
 * moonlight on the ground has the shadow of a hero in it, now and then of another one.
 *
 * The hero is drawn on top, in whole screen pixels, so they stay sharp. If a phone still
 * can't keep up, the camera, the light, the wind and the fire stop moving, and only a still is left.
 *
 * Until the picture is loaded there is a small still of the same place behind the hero, and
 * for good if it can't be loaded. Each hero's scene slowly covers the one before.
 */
public class HeroScene extends Group {

	//where things are in the pictures, from the 3D camera. 0,0 is the top left, 1 the height
	private static final float FEET_X = 0.5f * 16/9f;
	private static final float PIXEL  = 0.0107f;    //one of the hero's pixels
	private static final float FOCUS  = 8.961f;     //how far away the hero is
	private static final float VIEW   = 0.9123f;    //height of the picture, one unit away
	private static final float PITCH_SIN = 0.1342f, PITCH_COS = 0.9910f, CAMERA_Z = 3.4f;

	//the part of the picture's width that the upright pictures show
	private static final float TALL_PART = 1312/3640f;

	//the picture has this much of the changing light in it, the rest is added
	private static final float MIN_LIGHT = 0.74f;

	//the pictures are made smaller for small screens, as one that is bigger than the screen
	//is slower but not sharper
	private static final int TALL_HEIGHT = 2048, WIDE_HEIGHT = 1152;
	private static final float[] SIZES = {0.5f, 0.75f, 1};

	//if most frames take longer than at this many per second, all of this but the air stops moving
	private static final float SLOW = 25;

	//how far the camera goes to each side, and up and down
	private static final float SWAY_X = 0.26f, SWAY_Y = 0.05f;

	//how long it takes from one hero to the next, in seconds
	private static final float FADE = 0.45f;

	//for those who tap through them faster than that
	private static final int MAX_STAGES = 4;

	//colors of fire, from the coolest to the hottest
	private static final int[] FLAMES = {0xFF962808, 0xFFD63C0C, 0xFFF06E14, 0xFFF2BC1C,
			0xFFF0EE34, 0xFFF4F37D, 0xFFF5F4E8, 0xFFFAFAF8};

	//flames of torches and candles that are seen at once, and how many points of the picture
	//one of their glow covers
	private static final int MAX_PIECES = 16, GLOW_SIZE = 8;

	//how long the Kitsune stays a monster, and how fast the smoke around her is, in pictures per
	//second. She changes when it is the thickest. The monsters have two pictures each
	private static final float SHAPE_TIME = 0.85f, SMOKE_SPEED = 18, MONSTER_SPEED = 4;
	private static final int SMOKE = 7, THICKEST = 2;

	//where the moonlight falls while nobody is selected: left, right, top and bottom in the picture.
	//There is a second picture of it without that light, which is what the shadows are made of
	private static final float DARK_LEFT = FEET_X - 0.20f, DARK_RIGHT = FEET_X + 0.20f, DARK_TOP = 0.58f, DARK_BOTTOM = 0.84f;

	//shadows on the ground: how long, how far they lean to the side, how long one stays, and how
	//long it takes to become the next one
	private static final float SHADOW_LONG = 3.4f, SHADOW_LEAN = 0.06f, SHADOW_TIME = 4.5f, SHADOW_FADE = 1.2f;

	private static boolean slow; //this phone can't keep up

	/** Things in the air. */
	private enum Air {
		SNOW(0.6f), EMBER(0.8f), DUST(0.4f), LEAF(1.8f), PETAL(1.4f);

		private final float size; //in the hero's pixels

		Air(float size) {
			this.size = size;
		}
	}

	private enum Place {
		//the hero's picture: size and where their feet are, how many views. Then if the light
		//is a fire, and if there are pictures of the changing light and of beams
		WARRIOR	(HeroClass.WARRIOR,		26, 23, 18, 17, 2, false, true,  false, Air.SNOW,  Air.SNOW),
		MAGE	(HeroClass.MAGE,		15, 24, 7, 17, 2, true,  true,  false, Air.EMBER, Air.EMBER),
		ROGUE	(HeroClass.ROGUE,		14, 31, 7, 16, 2, true,  true,  true,  Air.DUST,  Air.DUST),
		HUNTRESS(HeroClass.HUNTRESS,	21, 25, 13, 17, 2, false, false, true,  Air.LEAF,  Air.DUST),
		DUELIST	(HeroClass.DUELIST,		21, 22, 14, 16, 2, false, false, true,  Air.PETAL, Air.DUST),
		CLERIC	(HeroClass.CLERIC,		15, 25, 7, 17, 2, false, false, true,  Air.DUST,  Air.DUST),
		ONI		(HeroClass.ONI,			44, 30, 28, 24, 3, true,  true,  false, Air.SNOW,  Air.SNOW),
		KITSUNE	(HeroClass.KITSUNE,		44, 34, 24, 28, 2, false, false, true,  Air.LEAF,  Air.DUST),
		//nobody is selected yet
		ENTRANCE(null,					0, 0, 0, 0, 1, true,  true,  false, Air.DUST,  Air.DUST);

		private final HeroClass cls;
		private final int width, height, feetX, feetY, views;
		private final boolean fire, glow, beams;
		private final Air first, last; //the first three rows of their picture, and the last one

		Place(HeroClass cls, int width, int height, int feetX, int feetY, int views,
				boolean fire, boolean glow, boolean beams, Air first, Air last) {
			this.cls = cls;
			this.width = width;
			this.height = height;
			this.feetX = feetX;
			this.feetY = feetY;
			this.views = views;
			this.fire = fire;
			this.glow = glow;
			this.beams = beams;
			this.first = first;
			this.last = last;
		}

		static Place of(HeroClass cls) {
			for (Place p : values()) if (p.cls == cls) return p;
			return null;
		}

		String dir() {
			return "splashes/" + name().toLowerCase(Locale.ENGLISH) + "/";
		}

		//the wide still
		String still() {
			return cls == null ? dir() + "plain.jpg" : cls.splashArt();
		}

		//if there are streams of fire
		boolean streams() {
			return this == MAGE;
		}

		//if there are torches or candles
		boolean flames() {
			return this == MAGE || this == ROGUE || this == CLERIC || this == ENTRANCE;
		}

		//if what is in the air gets round when it's out of focus. Where the hero's thing lies
		//around, everything is made of squares
		boolean discs() {
			return this == ROGUE || this == KITSUNE;
		}

		//how many monsters they can turn into
		int shapes() {
			return this == KITSUNE ? 5 : 0;
		}

		float feet() {
			return this == ONI || this == KITSUNE ? 0.76003f : 0.75420f;
		}

		//those in the cold can see their breath: where their mouth is, from their feet. 0 if not
		int mouthX() {
			return this == ONI ? 2 : this == WARRIOR ? 5 : 0;
		}

		int mouthY() {
			return this == ONI ? 8 : 9;
		}

		//how warm the light is on a snowflake: up to 1.3 next to the door or the sunset
		float warmth(float x, float y) {
			float dx = this == ONI ? (x - FEET_X) / 0.22f : (x - FEET_X - 0.20f) / 0.26f;
			float dy = this == ONI ? (y - 0.48f) / 0.12f  : (y - 0.31f) / 0.20f;
			return 1.3f - (float) Math.sqrt(dx * dx + dy * dy);
		}
	}

	private final Image plain;

	private Place shown;
	private Stage current;
	//the current one is at the end, after those it doesn't fully cover yet
	private final ArrayList<Stage> stages = new ArrayList<>();
	private Loader loader; //the last one, they work one after the other

	public HeroScene(Image plain) {
		this.plain = plain;
	}

	/** True if nothing of the plain background can be seen, so that it needn't be drawn. */
	public boolean covers() {
		return !stages.isEmpty() && stages.get(0).fade >= 1;
	}

	@Override
	public synchronized void update() {
		Place place = Place.of(GamesInProgress.selectedClass);
		if (place != shown) {
			shown = place;
			if (loader != null) loader.cancel();
			current = null;
			if (place != null) {
				try {
					add(current = new Stage(place));
					stages.add(current);
					if (stages.size() > MAX_STAGES) drop(stages.get(1));
				} catch (Throwable e) {
					Game.reportException(e);
					showPlain();
				}
			}
		}
		while (!stages.isEmpty() && stages.get(0) != current && (current == null || stages.get(1).fade >= 1)) {
			drop(stages.get(0));
		}

		if (current != null && current.picture == null && !current.failed) {
			if (loader == null || loader.unwanted || loader.place != current.place) {
				if (loader == null || !loader.isAlive()) loader = current.load();
			} else if (loader.failed()) {
				current.failed = true;
			} else if (stages.size() == 1) {
				//the pictures are big, so the last ones are gone before these are drawn
				Pixmap[] maps = loader.take();
				if (maps != null) current.build(maps, loader.parts());
			}
		}
		super.update();
	}

	//the still without a hero, if the pictures can't be loaded
	private void showPlain() {
		try {
			plain.texture(shown.still());
			plain.visible = true;
		} catch (Throwable e) {
			Game.reportException(e);
		}
	}

	private void drop(Stage stage) {
		stages.remove(stage);
		remove(stage);
		stage.destroy();
	}

	@Override
	public synchronized void destroy() {
		if (loader != null) loader.cancel();
		super.destroy();
	}

	/** Loads the pictures in the background, as they are too big to do it between two frames. */
	private static class Loader extends Thread {

		private final Place place;
		private final String[] files;
		private final String list; //of the parts
		private final float size;

		private Pixmap[] maps;
		private Parts[] parts;
		private boolean unwanted, failed;

		Loader(Place place, boolean tall, float size) {
			super("hero scene");
			this.place = place;
			list = place.dir() + (tall ? "tall" : "wide") + "_parts.bin";
			this.size = size;
			String name = place.dir() + (tall ? "tall" : "wide");
			files = new String[]{name + ".jpg", name + "_depth.png",
					place.dir() + "air.png",
					place.glow ? name + "_glow.png" : null, place.beams ? name + "_beam.png" : null,
					name + "_parts.png", place.flames() ? name + "_flames.png" : null,
					place.cls == null ? name + "_dark.jpg" : null};
			setDaemon(true);
			setPriority(MIN_PRIORITY);
		}

		@Override
		public void run() {
			Pixmap[] result = new Pixmap[files.length];
			try {
				for (int i = 0; i < result.length; i++) {
					synchronized (this) {
						if (unwanted) break;
					}
					if (files[i] != null) result[i] = new Pixmap(Gdx.files.internal(files[i]));
					if (i == 0 && size < 1) result[0] = shrink(result[0], size);
				}
				Parts[] parts = readParts(list);
				synchronized (this) {
					if (!unwanted) {
						this.parts = parts;
						maps = result;
						return;
					}
				}
			} catch (Throwable e) {
				//out of memory or a broken file: the still stays
				synchronized (this) {
					failed = true;
				}
				Game.reportException(e);
			}
			dispose(result);
		}

		/** What was loaded, only once, or null if that isn't done. */
		synchronized Pixmap[] take() {
			Pixmap[] result = maps;
			maps = null;
			return result;
		}

		synchronized Parts[] parts() {
			return parts;
		}

		synchronized boolean failed() {
			return failed;
		}

		synchronized void cancel() {
			unwanted = true;
			if (maps != null) dispose(maps);
			maps = null;
		}
	}

	private static void dispose(Pixmap[] maps) {
		for (Pixmap m : maps) if (m != null) m.dispose();
	}

	/** Makes a picture smaller: each new point is the average of those it covers. */
	static Pixmap shrink(Pixmap map, float size) {
		int w = map.getWidth(), h = map.getHeight(), w2 = Math.round(w * size), h2 = Math.round(h * size);
		if (map.getFormat() != Pixmap.Format.RGB888) return map;

		//the points of a row that are covered by each new one, and how much of them
		int[] from = new int[w2], to = new int[w2];
		float[] fromPart = new float[w2], toPart = new float[w2];
		for (int x = 0; x < w2; x++) {
			float a = x * w / (float) w2, b = (x + 1) * w / (float) w2;
			from[x] = (int) a;
			to[x] = Math.min(w - 1, (int) Math.ceil(b) - 1);
			fromPart[x] = Math.min(b, from[x] + 1) - a;
			toPart[x] = b - to[x];
		}

		byte[] row = new byte[3 * w], row2 = new byte[3 * w2];
		float[] sum = new float[3 * w2];
		Pixmap result = new Pixmap(w2, h2, Pixmap.Format.RGB888);
		ByteBuffer in = map.getPixels(), out = result.getPixels();
		float scale = w2 / (float) w * h2 / h;
		for (int y2 = 0; y2 < h2; y2++) {
			float top = y2 * h / (float) h2, bottom = (y2 + 1) * h / (float) h2;
			Arrays.fill(sum, 0);
			for (int y = (int) top; y < Math.min(h, bottom); y++) {
				float part = (Math.min(bottom, y + 1) - Math.max(top, y)) * scale;
				((Buffer) in).position(3 * w * y);
				in.get(row);
				for (int x = 0; x < w2; x++) {
					for (int c = 0; c < 3; c++) {
						float v = (row[3 * from[x] + c] & 0xFF) * fromPart[x];
						for (int i = from[x] + 1; i < to[x]; i++) v += row[3 * i + c] & 0xFF;
						if (to[x] > from[x]) v += (row[3 * to[x] + c] & 0xFF) * toPart[x];
						sum[3 * x + c] += v * part;
					}
				}
			}
			for (int i = 0; i < sum.length; i++) row2[i] = (byte) Math.min(255, (int) (sum[i] + 0.5f));
			((Buffer) out).position(3 * w2 * y2);
			out.put(row2);
		}
		((Buffer) in).position(0);
		((Buffer) out).position(0);
		map.dispose();
		return result;
	}

	private static SmartTexture texture(Pixmap map, int filter) {
		SmartTexture tx = TextureCache.get(map);
		tx.filter(filter, filter);
		tx.wrap(Texture.CLAMP, Texture.CLAMP);
		return tx;
	}

	private static float align(float v) {
		return Math.round(v * Camera.main.zoom) / Camera.main.zoom;
	}

	//if there is any light in one cell of a grid
	private static boolean isLit(Pixmap map, int column, int row, int columns, int rows) {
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

		protected void draw(SmartTexture tx, int count, float alpha) {
			draw(tx, 0, count, 1, alpha);
		}

		protected void draw(SmartTexture tx, int first, int count, float color, float alpha) {
			NoosaScript script = NoosaScript.get();
			tx.bind();
			script.camera(camera());
			script.uModel.valueM4(matrix);
			script.lighting(color, color, color, alpha, 0, 0, 0, 0);
			script.drawQuadSet(buffer, count, first);
		}

		@Override
		public void destroy() {
			super.destroy();
			if (buffer != null) buffer.delete();
		}
	}

	/** Where the things are that move by themselves, and how they do it. */
	private static class Parts {

		private final int count;
		private final FloatBuffer data;

		Parts(DataInputStream in, int count) throws IOException {
			this.count = count;
			data = ByteBuffer.allocateDirect(count * 4 * WindScript.CORNER * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
			float[] corner = new float[WindScript.CORNER];
			for (int i = 0; i < count; i++) {
				//the same for all corners: where it is in the texture, and then see WindScript
				int left = in.readShort(), top = in.readShort(), right = in.readShort(), bottom = in.readShort();
				corner[6] = in.readShort() / 200000f;
				corner[7] = in.readByte() / 100f;
				corner[10] = in.readByte();
				//neighbours overlap a bit, so that no gap can open between them
				float over = in.readByte() / 100f;
				corner[8] = in.readShort() / 1000f;
				for (int c = 0; c < 4; c++) {
					corner[0] = in.readFloat();
					corner[1] = in.readFloat();
					corner[2] = in.readShort() / 100000f;
					corner[3] = in.readShort() / 200000f;
					corner[4] = c == 1 || c == 2 ? right + over : left - over;
					corner[5] = c >= 2 ? bottom + over : top - over;
					corner[9] = in.readShort() / 200000f;
					data.put(corner);
				}
			}
			((Buffer) data).position(0);
		}
	}

	//those behind the fire, and those in front of it
	private static Parts[] readParts(String file) throws IOException {
		DataInputStream in = new DataInputStream(new BufferedInputStream(Gdx.files.internal(file).read()));
		try {
			int count = in.readShort(), behind = in.readShort();
			return new Parts[]{new Parts(in, behind), new Parts(in, count - behind)};
		} finally {
			in.close();
		}
	}

	/** Where the squares of one stream of fire are. */
	private static class Stream {

		private static final float UNIT = 8192; //the height of the picture

		private final int length, width; //in squares
		private final float tail, heat;  //the part of it that gets thinner, and how hot it is
		private final float[] x, y, near; //of their corners

		Stream(DataInputStream in) throws IOException {
			length = in.readShort();
			width = in.readByte();
			tail = in.readShort() / 1000f;
			heat = in.readShort() / 1000f;
			x = new float[(length + 1) * (width + 1)];
			y = new float[x.length];
			near = new float[x.length];
			for (int i = 0; i < x.length; i++) {
				x[i] = in.readShort() / UNIT;
				y[i] = in.readShort() / UNIT;
				near[i] = in.readShort() / 100000f;
			}
		}
	}

	/**
	 * The scene of one class. The still and the hero are there at once and slowly cover what
	 * was there before. When the rest is loaded it is drawn below the still, which then slowly
	 * vanishes. If the rest appeared instead, the ground could be seen through the plants on it.
	 */
	private class Stage extends Group {

		private final Place place;
		private final Pixmap people; //null if nobody is there, and so are the hero's pictures
		private final Image still;
		private final Image hero, heroLit;
		private final Group scenery = new Group(), behind = new Group(), front = new Group(); //of the hero

		private Pixmap[] maps; //what the place is drawn with
		private Grid picture;
		private Beams beams;
		private Fire fire;
		private Front inFront; //of the fire
		private Flames flames;
		private Moving farParts, nearParts; //behind and in front of the fire
		private Flakes farFlakes, nearFlakes;
		private Shadows shadows; //of those who aren't there
		private Eyes eyes;
		private final boolean tall;
		private boolean failed;

		private float px, py, ph; //the picture's place and height on the screen
		private float fade;       //how much of the stage can be seen
		private float alpha;      //and of the picture, as the still vanishes
		private float air;        //and of what is in the air
		private float time;

		private float slowFrames; //the part of the last frames that were too slow
		private float moving = slow ? 0 : 1;
		private float swaying;    //the camera and the wind start slowly
		private float windTime;

		private float light = 1, lightGoal = 1, lightDelay;
		private int view, nextView; //0 is to the right, the last one to the left
		private float viewDelay = 5;
		private Image smoke;
		private int shape = -1, nextShape = -1, lastShape = -1; //the monster, -1 is herself
		private int shown;
		private float shapeTime, shapeDelay = Random.Float(3, 5), smoking = SMOKE;
		private float breath = 9, breathDelay = 3;

		Stage(Place place) {
			this.place = place;
			tall = Camera.main.width / (float) Camera.main.height < TALL_PART * 16/9f * 0.97f;
			still = new Image(tall ? (Object) (place.dir() + "tall_plain.jpg") : place.still());
			still.texture.filter(Texture.LINEAR, Texture.LINEAR);
			add(scenery);
			add(still);
			add(behind);
			if (place.cls == null) {
				people = null;
				hero = heroLit = null;
				add(front);
				return;
			}
			people = new Pixmap(Gdx.files.internal(place.dir() + "hero.png"));
			SmartTexture tx = texture(people, Texture.NEAREST);
			add(hero = new Image(tx, 0, 0, place.width, place.height));
			add(heroLit = new Image(tx, 0, place.height, place.width, place.height));
			if (place.shapes() > 0) {
				add(smoke = new Image(tx, 0, 2 * place.height, place.width, place.height));
				smoke.visible = false;
				viewDelay = 2;
			}
			add(front);
		}

		Loader load() {
			int size = 0;
			while (size < 2 && plain.height() * Camera.main.zoom > 1.1f * SIZES[size] * (tall ? TALL_HEIGHT : WIDE_HEIGHT)) size++;
			Loader loader = new Loader(place, tall, SIZES[size]);
			loader.start();
			return loader;
		}

		void build(Pixmap[] maps, Parts[] parts) {
			this.maps = maps;
			try {
				SmartTexture flakes = texture(maps[2], Texture.LINEAR);
				Grid grid = new Grid(maps[0], maps[3], maps[1]);
				scenery.add(grid);
				SmartTexture things = texture(maps[5], Texture.LINEAR);
				scenery.add(farParts = new Moving(parts[0], things));
				if (place.glow) scenery.add(new Glow(grid));
				if (place.streams()) addFire(grid);
				if (place.flames()) addFlames(grid);
				scenery.add(nearParts = new Moving(parts[1], things));
				if (place.beams) scenery.add(beams = new Beams(maps[4]));
				if (maps[7] != null) {
					behind.add(shadows = new Shadows(texture(maps[7], Texture.LINEAR), grid));
					behind.add(eyes = new Eyes(grid));
				}
				behind.add(farFlakes = new Flakes(flakes, 34, FOCUS, 15.5f, 0));
				front.add(nearFlakes = new Flakes(flakes, 18, 4, FOCUS, 3));
				picture = grid;
			} catch (Throwable e) {
				failed = true;
				scenery.visible = behind.visible = front.visible = false;
				Game.reportException(e);
			}
		}

		private void addFire(Grid grid) throws IOException {
			DataInputStream in = new DataInputStream(new BufferedInputStream(
					Gdx.files.internal(place.dir() + "fire.bin").read()));
			try {
				scenery.add(fire = new Fire(in, in.readShort()));
				scenery.add(inFront = new Front(in, in.readShort(), grid));
			} finally {
				in.close();
			}
		}

		private void addFlames(Grid grid) throws IOException {
			DataInputStream in = new DataInputStream(new BufferedInputStream(
					Gdx.files.internal(place.dir() + (tall ? "tall" : "wide") + "_flames.bin").read()));
			try {
				scenery.add(flames = new Flames(in, texture(maps[6], Texture.LINEAR), grid));
			} finally {
				in.close();
			}
		}

		@Override
		public synchronized void destroy() {
			super.destroy();
			free(people);
			if (maps != null) for (Pixmap m : maps) free(m);
			maps = null;
		}

		private void free(Pixmap m) {
			if (m == null) return;
			if (TextureCache.contains(m)) TextureCache.remove(m);
			else m.dispose();
		}

		private float stageAlpha() {
			return fade * fade * (3 - 2 * fade);
		}

		private float wind() {
			return moving * swaying * swaying * (3 - 2 * swaying);
		}

		private float stillAlpha() {
			return stageAlpha() * (1 - alpha * alpha * (3 - 2 * alpha));
		}

		@Override
		public synchronized void update() {
			float t = Math.min(Game.elapsed, 0.1f);
			time += t;
			//in small steps even if a frame takes long
			float step = Math.min(t, 0.05f);
			fade = Math.min(1, fade + step / FADE);
			if (picture != null) {
				air = Math.min(1, air + 3 * step);
				//slow phones only get the still, as that is a lot less to draw
				if (slow && moving <= 0) alpha = Math.max(0, alpha - step);
				else if (fade >= 1) alpha = Math.min(1, alpha + 3 * step);
				scenery.visible = alpha > 0;
				swaying = Math.min(1, swaying + 0.4f * step);
			}

			if (alpha >= 1 && fade >= 1 && !slow) {
				//frames are counted, not their time: fast phones have a few long ones too,
				//for example after switching between apps
				slowFrames += ((Game.elapsed > 1 / SLOW ? 1 : 0) - slowFrames) * 0.03f;
				slow = slowFrames > 0.7f;
			}
			if (slow) moving = Math.max(0, moving - 0.5f * t);

			//a fire mostly glows, and sometimes sinks for a moment. The sun has slow clouds. But
			//not while the still vanishes, as that is always bright
			if (alpha >= 1) lightDelay -= t;
			if (lightDelay < 0) {
				lightDelay = place.fire ? Random.Float(0.25f, 0.8f) : Random.Float(2.5f, 5);
				lightGoal = !place.fire ? Random.Float(0.78f, 1) : Random.Float() < 0.08f ? MIN_LIGHT : Random.Float(0.86f, 1);
			}
			light += (lightGoal - light) * Math.min(1, t * (place.fire ? 5 : 0.7f));

			if (hero != null) turn(t);

			if (picture != null) {
				farFlakes.move(t);
				nearFlakes.move(t);
				if (fire != null) fire.move(moving * t);
				if (flames != null) flames.move(moving * t);
				if (shadows != null) {
					shadows.move(t);
					eyes.move(t);
				}
				windTime = (windTime + moving * t) % WindScript.LOOP;
			}
		}

		/** They stand still and look to the right, and only now and then to the other side. */
		private void turn(float t) {
			if (smoke != null) changeShape(t);
			if (smoke == null || isCalm()) viewDelay -= t;
			if (viewDelay <= 0) {
				int left = place.views - 1;
				boolean turning = view > 0 && view < left;
				if (!turning) nextView = view == 0 ? left : 0;
				if (turning || left == 1) {
					view = nextView;
					viewDelay = view == 0 ? Random.Float(4.5f, 5.5f) : Random.Float(2.5f, 3.5f);
					//the Kitsune has less time for it between her changes
					if (smoke != null) viewDelay -= view == 0 ? 2 : 1;
				} else {
					view = 1;
					viewDelay = 0.22f;
				}
				hero.frame(view * place.width, 0, place.width, place.height);
				heroLit.frame(view * place.width, place.height, place.width, place.height);
			}

			breathDelay -= t;
			breath += t;
			if (breathDelay <= 0) {
				breathDelay = 6.5f;
				breath = 0;
			}
		}

		/** The Kitsune is herself, and does not change right before or after this. */
		private boolean isCalm() {
			return shape < 0 && smoking >= SMOKE && shapeTime > 0.6f && shapeTime < shapeDelay - 0.6f;
		}

		/** The Kitsune turns into a monster now and then, only for a moment, and keeps her tail. */
		private void changeShape(float t) {
			int before = (int) smoking;
			smoking = Math.min(SMOKE, smoking + SMOKE_SPEED * t);
			if (before < THICKEST && smoking >= THICKEST) {
				shape = nextShape;
				shapeTime = 0;
			}
			if (smoking >= SMOKE || shape != -1) shapeTime += t;
			if (smoking >= THICKEST && shape == nextShape && shapeTime >= (shape < 0 ? shapeDelay : SHAPE_TIME)) {
				if (shape < 0) {
					//all of them once, in any order, before one comes again
					if (shown == (1 << place.shapes()) - 1) shown = 0;
					do nextShape = Random.Int(place.shapes()); while (nextShape == lastShape || (shown & 1 << nextShape) != 0);
					lastShape = nextShape;
					shown |= 1 << nextShape;
				} else {
					nextShape = -1;
					shapeDelay = Random.Float(3, 5);
				}
				smoking = 0;
			}
			int column = shape < 0 ? view : place.views + 2 * shape + (int) (shapeTime * MONSTER_SPEED) % 2;
			hero.frame(column * place.width, 0, place.width, place.height);
			heroLit.frame(column * place.width, place.height, place.width, place.height);
			smoke.visible = smoking < SMOKE;
			if (smoke.visible) smoke.frame((int) smoking * place.width, 2 * place.height, place.width, place.height);
		}

		@Override
		public synchronized void draw() {
			//only now, as the plain picture moves in landscape
			px = plain.x;
			py = plain.y;
			ph = plain.height();
			still.scale.set(ph / still.height);
			still.x = px + (ph * 16/9f - still.width()) / 2;
			still.y = py;
			still.am = stillAlpha();
			still.visible = alpha < 1;

			//a slow sway of the camera
			float sway = wind();
			float swayX = sway * SWAY_X * (float) Math.sin(time * 0.35f);
			float swayY = sway * SWAY_Y * (float) Math.sin(time * 0.26f + 1);

			//whole screen pixels, so that the hero's squares are all the same size
			float zoom = Camera.main.zoom;
			float p = Math.max(1, Math.round(PIXEL * ph * zoom)) / zoom;

			if (hero != null) put(hero, heroLit, p, px + FEET_X * ph - place.feetX * p, py + place.feet() * ph - place.feetY * p);
			if (smoke != null) {
				smoke.scale.set(p);
				smoke.x = hero.x;
				smoke.y = hero.y;
				smoke.am = stageAlpha();
			}

			if (picture != null) placePicture(swayX, swayY, p);
			super.draw();
		}

		private void placePicture(float swayX, float swayY, float p) {
			picture.place(swayX, swayY);
			if (beams != null) beams.place();
			if (fire != null) {
				fire.place(swayX, swayY);
				inFront.place(swayX, swayY);
			}
			if (flames != null) flames.place(swayX, swayY);
			farParts.place(swayX, swayY);
			nearParts.place(swayX, swayY);
			farFlakes.place(swayX);
			nearFlakes.place(swayX);
			if (hero == null) {
				shadows.place(swayX, swayY);
				eyes.place(swayX, swayY);
				for (int i = 0; i < 3; i++) nearFlakes.square(i, 0, 0, 0, -1);
				return;
			}
			boolean turning = view > 0 && view < place.views - 1;
			for (int i = 0; i < 3; i++) {
				//breath, in whole pixels from the mouth to where they look
				float age = breath - 0.3f * i;
				int strength = place.mouthX() == 0 || age <= 0 || age >= 2.4f || turning ? -1 : (int) (3 * (1 - age / 2.4f));
				int side = view == 0 ? 1 : -1;
				nearFlakes.square(i, hero.x + (place.feetX + side * (place.mouthX() + Math.round(age * 2.2f + i))) * p,
						hero.y + (place.feetY - place.mouthY() - Math.round(age * 1.2f + i * 0.5f)) * p, p, strength);
			}
		}

		private void put(Image dim, Image lit, float scale, float x, float y) {
			dim.scale.set(scale);
			lit.scale.set(scale);
			dim.x = lit.x = align(x);
			dim.y = lit.y = align(y);
			dim.am = stageAlpha();
			//drawn over the dim one: how much of the light they get
			lit.am = stageAlpha() * (MIN_LIGHT + moving * (light - MIN_LIGHT));
		}

		/** Everything but the hero. */
		private class Grid extends Quads {

			private final SmartTexture picture, glow;
			private final int columns, rows;
			private final float[] near; //for each point of the grid, 0 is as far away as the hero is
			private final int[] cells;  //those with changing light come first
			private int lit;
			private int used;           //just one big cell if nothing moves

			Grid(Pixmap picture, Pixmap glow, Pixmap depth) {
				super((depth.getWidth() - 1) * (depth.getHeight() - 1));
				this.picture = texture(picture, Texture.LINEAR);
				this.glow = glow == null ? null : texture(glow, Texture.LINEAR);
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
					if (glow != null && isLit(glow, i % columns, i / columns, columns, rows)) cells[lit++] = i;
					else cells[--dark] = i;
				}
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

			//how far away something in the picture is, as in 'near'
			float nearAt(float u, float v) {
				float x = GameMath.gate(0, u, 0.9999f) * columns, y = GameMath.gate(0, v, 0.9999f) * rows;
				int i = (int) y * (columns + 1) + (int) x;
				float dx = x - (int) x, dy = y - (int) y;
				return (near[i] * (1 - dx) + near[i + 1] * dx) * (1 - dy)
						+ (near[i + columns + 1] * (1 - dx) + near[i + columns + 2] * dx) * dy;
			}

			@Override
			public void draw() {
				super.draw();
				//nothing shines through it, which is less work for the phone
				Blending.disable();
				draw(picture, used, 1);
				Blending.enable();
			}

			/** Draws parts of the picture once more. */
			void paint(Quads parts, int count) {
				parts.draw(picture, count, 1);
				shine(parts, count);
			}

			/** Draws the light that is on the first ones. */
			void shine(Quads parts, int lit) {
				float more = moving * (light - MIN_LIGHT);
				if (more > 0.004f && lit > 0) {
					Blending.setLightMode();
					parts.draw(glow, lit, more);
					Blending.setNormalMode();
				}
			}
		}

		/** The light on the picture and on what moves in it. */
		private class Glow extends Visual {

			private final Grid grid;

			Glow(Grid grid) {
				super(0, 0, 0, 0);
				this.grid = grid;
			}

			@Override
			public void draw() {
				super.draw();
				grid.shine(grid, grid.lit);
			}
		}

		/** Streams of fire: squares that change their color. */
		private class Fire extends Quads {

			private static final int STEPS = 12;    //how often they change, per second

			private final byte[] noise = new byte[64 * 8];
			private final Stream[] streams;
			private final int[] stream, along, across; //where each square is, the nearest ones are last
			private final float[] heat;                //how hot it is there on average
			private final int[] color;                 //0 is the coolest one, -1 if there is no fire
			private int used;
			private float burning;
			private int step = -1;

			Fire(DataInputStream in, int count) throws IOException {
				super(count);
				in.readFully(noise);
				streams = new Stream[in.readByte()];
				for (int i = 0; i < streams.length; i++) streams[i] = new Stream(in);
				stream = new int[count];
				along = new int[count];
				across = new int[count];
				heat = new float[count];
				color = new int[count];
				for (int i = 0; i < count; i++) {
					stream[i] = in.readByte();
					along[i] = in.readShort();
					across[i] = in.readByte();
					Stream s = streams[stream[i]];
					float u = (along[i] + 0.5f) / s.length, side = Math.abs((across[i] + 0.5f) / s.width * 2 - 1);
					heat[i] = 1.02f * (float) (Math.pow(Math.min(1, u / 0.12f), 0.7f) * Math.pow(Math.min(1, (1 - u) / s.tail), 0.8f))
							- 0.80f * side;
				}
				move(0);
			}

			//smooth noise from 0 to 1, that repeats
			private float noise(float u, float v) {
				int a = (int) Math.floor(u), b = (int) Math.floor(v);
				float f = u - a, g = v - b;
				f = f * f * (3 - 2 * f);
				g = g * g * (3 - 2 * g);
				return ((at(a, b) * (1 - f) + at(a + 1, b) * f) * (1 - g)
						+ (at(a, b + 1) * (1 - f) + at(a + 1, b + 1) * f) * g) / 255f;
			}

			private int at(int a, int b) {
				return noise[(a & 63) * 8 + (b & 7)] & 0xFF;
			}

			void move(float t) {
				burning += t;
				if (step == (int) (burning * STEPS)) return;
				step = (int) (burning * STEPS);
				float time = step / (float) STEPS;
				for (int i = 0; i < color.length; i++) color[i] = flowing(i, stream[i], time);
			}

			private int flowing(int i, int s, float time) {
				float a = along[i], b = across[i];
				float n = (noise((a - 9 * time) / 12 + s * 7.3f, b / 2.4f + s)
						+ 0.50f * noise((a - 14 * time) / 6 + s * 3.1f, b / 1.2f + s + 3)
						+ 0.25f * noise((a - 20 * time) / 3 + s * 5.7f, b / 0.8f + s + 5)) / 1.75f;
				float h = heat[i] + (n - 0.5f) * 1.55f - 0.18f;
				return h <= 0 ? -1 : Math.min(7, (int) (h / 0.95f * streams[s].heat * 0.86f * 8.8f));
			}

			void place(float swayX, float swayY) {
				int i = 0;
				used = 0;
				for (int n = 0; n < color.length; n++) {
					if (color[n] < 0) continue;
					used++;
					Stream s = streams[stream[n]];
					float u = (color[n] + 0.5f) / FLAMES.length;
					for (int corner = 0; corner < 4; corner++) {
						int c = (across[n] + (corner >= 2 ? 1 : 0)) * (s.length + 1) + along[n] + (corner == 1 || corner == 2 ? 1 : 0);
						v[i++] = px + (s.x[c] - swayX / VIEW * s.near[c]) * ph;
						v[i++] = py + (s.y[c] + swayY / VIEW * s.near[c]) * ph;
						v[i++] = u;
						v[i++] = 0.5f;
					}
				}
				changed();
			}

			@Override
			public void draw() {
				super.draw();
				if (used > 0) draw(TextureCache.createGradient(FLAMES), used, 1);
			}
		}

		/**
		 * The flames of torches and candles. They were made in 3D like the picture, with the same
		 * light and blur: a small picture of each flame for each step, and the glow around all of
		 * them, which gets stronger and weaker. Each flame moves with the place in the picture
		 * where it burns, so it never leaves its candle.
		 */
		private class Flames extends Quads {

			private final SmartTexture picture;
			private final int speed;            //steps per second
			private final float[] glow;         //how strong it is in each step
			private final float[] near;         //for each flame, and then the glow, as in the grid
			private final int[] first;          //the first piece of each step, and the end of the last one
			private final int[] flame;          //the one that each piece belongs to. The glow is the first piece
			private final int[] sides;          //of the pieces: place and size in the picture, place and size in the texture
			private float burning;

			Flames(DataInputStream in, SmartTexture picture, Grid grid) throws IOException {
				super(1 + MAX_PIECES);
				this.picture = picture;
				speed = in.readByte();
				glow = new float[in.readByte()];
				near = new float[in.readByte() + 1];
				int[] big = new int[6]; //the glow is as smooth as a much smaller picture
				for (int i = 0; i < big.length; i++) big[i] = in.readShort();
				for (int i = 0; i < glow.length; i++) glow[i] = in.readByte() / 100f;
				float height = tall ? TALL_HEIGHT : WIDE_HEIGHT, width = height * 16/9f * (tall ? TALL_PART : 1);
				for (int i = 0; i < near.length - 1; i++) {
					near[i] = grid.nearAt(in.readShort() / width, in.readShort() / height);
					near[near.length - 1] += near[i] / (near.length - 1);
				}

				int count = 1 + in.readShort();
				first = new int[glow.length + 1];
				flame = new int[count];
				sides = new int[8 * count];
				flame[0] = near.length - 1;
				for (int i = 0; i < 4; i++) sides[i] = GLOW_SIZE * big[i];
				sides[4] = big[4];
				sides[5] = big[5];
				sides[6] = big[2];
				sides[7] = big[3];
				for (int i = 1; i < count; i++) {
					//sorted by their steps
					first[in.readByte() + 1] = i + 1;
					flame[i] = in.readByte();
					for (int j = 0; j < 6; j++) sides[8 * i + j] = in.readShort();
					sides[8 * i + 6] = sides[8 * i + 2];
					sides[8 * i + 7] = sides[8 * i + 3];
				}
				first[0] = 1;
				for (int i = 1; i < first.length; i++) first[i] = Math.max(first[i], first[i - 1]);
			}

			void move(float t) {
				burning = (burning + t * speed) % glow.length;
			}

			private int step() {
				return Math.min(glow.length - 1, (int) burning);
			}

			private int pieces() {
				return Math.min(MAX_PIECES, first[step() + 1] - first[step()]);
			}

			void place(float swayX, float swayY) {
				put(0, 0, swayX, swayY);
				for (int i = 0; i < pieces(); i++) put(1 + i, first[step()] + i, swayX, swayY);
				changed();
			}

			private void put(int quad, int piece, float swayX, float swayY) {
				float scale = ph / (tall ? TALL_HEIGHT : WIDE_HEIGHT);
				float w = ph * 16/9f * (tall ? TALL_PART : 1), edge = px + (ph * 16/9f - w) / 2;
				int s = 8 * piece;
				float left = edge + sides[s] * scale - swayX / VIEW * near[flame[piece]] * ph;
				float top = py + sides[s + 1] * scale + swayY / VIEW * near[flame[piece]] * ph;
				float width = sides[s + 2] * scale, height = sides[s + 3] * scale;
				//they end where the picture does
				float from = GameMath.gate(0, (edge - left) / width, 1), to = GameMath.gate(0, (edge + w - left) / width, 1);
				for (int corner = 0, i = 16 * quad; corner < 4; corner++) {
					float x = corner == 1 || corner == 2 ? to : from, y = corner >= 2 ? 1 : 0;
					v[i++] = left + x * width;
					v[i++] = top + y * height;
					v[i++] = (sides[s + 4] + x * sides[s + 6]) / picture.width;
					v[i++] = (sides[s + 5] + y * sides[s + 7]) / picture.height;
				}
			}

			@Override
			public void draw() {
				super.draw();
				float part = burning - step();
				float strength = glow[step()] * (1 - part) + glow[(step() + 1) % glow.length] * part;
				//the flames cover what is behind them, the light around them is added to it
				Gdx.gl.glBlendFunc(Gdx.gl.GL_ONE, Gdx.gl.GL_ONE_MINUS_SRC_ALPHA);
				draw(picture, 0, 1, strength, strength);
				draw(picture, 1, pieces(), 1, 1);
				Blending.setNormalMode();
			}
		}

		/** Plants, books and so on, the nearest ones last. */
		private class Moving extends Visual {

			private final Parts parts;
			private final SmartTexture picture;
			private Vertexbuffer buffer;
			private float swayX, swayY;

			Moving(Parts parts, SmartTexture picture) {
				super(0, 0, 0, 0);
				this.parts = parts;
				this.picture = picture;
			}

			void place(float swayX, float swayY) {
				this.swayX = swayX / VIEW;
				this.swayY = swayY / VIEW;
			}

			@Override
			public void draw() {
				super.draw();
				if (parts.count == 0) return;
				if (buffer == null) buffer = new Vertexbuffer(parts.data);
				picture.bind();
				WindScript script = WindScript.get();
				script.place(Camera.main, px, py, ph);
				script.move(swayX, swayY, wind(), windTime);
				//things at the edge of the picture end there, like the picture does
				float margin = tall ? (1 - TALL_PART) / 2 * 16/9f * ph : 0;
				script.clip(Camera.main, px + margin, py, px + ph * 16/9f - margin, py + ph);
				script.draw(buffer, parts.count, picture.width, picture.height);
				NoosaScript.get().resetCamera();
			}

			@Override
			public void destroy() {
				super.destroy();
				if (buffer != null) buffer.delete();
			}
		}

		/** The parts of the picture that are in front of the fire. */
		private class Front extends Quads {

			private final Grid grid;
			private final float[] sides; //left, right, top and bottom of each

			Front(DataInputStream in, int count, Grid grid) throws IOException {
				super(count);
				this.grid = grid;
				sides = new float[4 * count];
				for (int i = 0; i < sides.length; i++) sides[i] = in.readShort() / Stream.UNIT;
			}

			void place(float swayX, float swayY) {
				float part = tall ? TALL_PART : 1;
				for (int n = 0, i = 0; n < sides.length; n += 4) {
					//in parts of the picture, which can be too narrow for it
					float u1 = GameMath.gate(0, (sides[n] * 9/16f - 0.5f) / part + 0.5f, 1);
					float u2 = GameMath.gate(0, (sides[n + 1] * 9/16f - 0.5f) / part + 0.5f, 1);
					//most of them are strips on top of each other. The edge between two has to be the same
					//line for both, or the fire could be seen between them. So all on one side of the
					//picture move up and down like the place in the middle of them
					float middle = ((sides[n] + sides[n + 1] < 16/9f ? 0.41f : 0.55f) - 0.5f) / part + 0.5f;
					for (int corner = 0; corner < 4; corner++) {
						float u = corner == 1 || corner == 2 ? u2 : u1, y = corner >= 2 ? sides[n + 3] : sides[n + 2];
						v[i++] = px + (((1 - part) / 2 + u * part) * 16/9f - swayX / VIEW * grid.nearAt(u, y)) * ph;
						v[i++] = py + (y + swayY / VIEW * grid.nearAt(middle, y)) * ph;
						v[i++] = u;
						v[i++] = y;
					}
				}
				changed();
			}

			@Override
			public void draw() {
				super.draw();
				grid.paint(this, sides.length / 4);
			}
		}

		/**
		 * The shadows of heroes who aren't there. A shadow is the ground without the moonlight, seen
		 * through a hole that looks like them: one square on the ground for each of their pixels.
		 * They start where the feet of the hero will be, so whoever is selected stands in their own.
		 */
		private class Shadows extends Quads {

			private static final int MOST = 640; //squares of one of them

			private final SmartTexture ground;
			private final Grid grid;
			private final ArrayList<int[]> all = new ArrayList<>(); //x and height of each pixel, from the feet

			private int now = -1, before = -1; //-1: only the empty light
			private float time = SHADOW_TIME - 1;
			private int usedNow, usedBefore;

			Shadows(SmartTexture ground, Grid grid) {
				super(2 * MOST);
				this.ground = ground;
				this.grid = grid;
				//only of those who can be selected
				for (Place p : Place.values()) if (p.cls != null && p.cls.isUnlocked()) all.add(pixels(p));
				Random.shuffle(all);
			}

			private int[] pixels(Place p) {
				Pixmap people = new Pixmap(Gdx.files.internal(p.dir() + "hero.png"));
				int[] result = new int[2 * MOST];
				int n = 0;
				for (int y = 0; y < p.feetY; y++) {
					for (int x = 0; x < p.width && n < result.length; x++) {
						if (solid(people, p, x, y)) {
							result[n++] = x - p.feetX;
							result[n++] = p.feetY - 1 - y;
						}
					}
				}
				people.dispose();
				//what they hold, from the top down. Without it most of them have the same shadow
				String[] held = held(p.cls);
				for (int row = 0; row < held.length; row++) {
					for (int x = 0; x < held[row].length() && n < result.length; x++) {
						if (held[row].charAt(x) == '#') {
							result[n++] = 5 + x;
							result[n++] = held.length - 1 - row;
						}
					}
				}
				return Arrays.copyOf(result, n);
			}

			//the left end is at their hand, the last row on the ground
			private String[] held(HeroClass cls) {
				switch (cls) {
					case WARRIOR: //sword
						return new String[]{"...#", "...##", "...##", "...##", "...##", "...##", "...##", "...##", "...##",
								"...##", "...##", ".######", "####", "...##", "...##", "", "", "", ""};
					case MAGE: //staff
						return new String[]{"..###", "..#.#", "..###", "...#", "...#", "...#", "...#", "...#", "...#", "...#",
								"...#", "...#", "####", "...#", "...#", "...#", "...#", "...#", "...#", "...#"};
					case ROGUE: //dagger
						return new String[]{"...#", "...#", "..##", "..##", "..##", ".####", "###", "..#", "", "", "", ""};
					case HUNTRESS: //bow
						return new String[]{"..##", "..#.#", "..#..#", "..#...#", "..#...#", "..#...#", "..#...#", "#######", "..#...#",
								"..#...#", "..#...#", "..#...#", "..#..#", "..#.#", "..##", "", ""};
					case DUELIST: //rapier
						return new String[]{"...#", "...#", "...#", "...#", "...#", "...#", "...#", "...#", "...#", "...#", "...#",
								"...#", "..###", "####", "...#", "", "", "", "", ""};
					case CLERIC: //mace
						return new String[]{"...##", "..####", "..####", "..####", "...##", "...#", "...#", "...#", "...#", "####",
								"...#", "...#", "", "", "", ""};
					default: //horns or ears are enough
						return new String[0];
				}
			}

			//not the dark line around them, or there would be no space between their legs
			private boolean solid(Pixmap people, Place p, int x, int y) {
				if (!filled(people, p, x, y)) return false;
				int c = people.getPixel(x, p.height + y);
				if (Math.max(c >>> 24, Math.max(c >> 16 & 0xFF, c >> 8 & 0xFF)) >= 60) return true;
				return filled(people, p, x - 1, y) && filled(people, p, x + 1, y)
						&& filled(people, p, x, y - 1) && filled(people, p, x, y + 1);
			}

			//the second row has only the hero, without the shadow they have in their own place
			private boolean filled(Pixmap people, Place p, int x, int y) {
				return x >= 0 && y >= 0 && x < p.width && y < p.height
						&& (people.getPixel(x, p.height + y) & 0xFF) > 250;
			}

			void move(float t) {
				time += t;
				if (time < SHADOW_TIME || all.isEmpty()) return;
				time = 0;
				before = now;
				now = (now + 1) % all.size();
			}

			void place(float swayX, float swayY) {
				usedNow = put(now, 0, swayX, swayY);
				usedBefore = put(before, usedNow, swayX, swayY);
				if (usedNow + usedBefore > 0) changed();
			}

			private int put(int which, int first, float swayX, float swayY) {
				if (which < 0) return 0;
				int[] pixels = all.get(which);
				float part = tall ? TALL_PART : 1, square = PIXEL * FOCUS * VIEW;
				int i = 16 * first;
				for (int n = 0; n < pixels.length; n += 2) {
					for (int corner = 0; corner < 4; corner++) {
						float side = pixels[n] + (corner == 1 || corner == 2 ? 1 : 0);
						float back = (pixels[n + 1] + (corner >= 2 ? 0 : 1)) * SHADOW_LONG;
						//on the ground, seen from the camera
						float away = back * square;
						float z = FOCUS + away * PITCH_COS;
						float x = FEET_X + (side + back * SHADOW_LEAN) * square / (z * VIEW);
						float y = 0.5f + ((place.feet() - 0.5f) * FOCUS * VIEW - away * PITCH_SIN) / (z * VIEW);
						float near = grid.nearAt((x - FEET_X) / (16/9f * part) + 0.5f, y);
						v[i++] = px + (x - swayX / VIEW * near) * ph;
						v[i++] = py + (y + swayY / VIEW * near) * ph;
						v[i++] = (x - DARK_LEFT) / (DARK_RIGHT - DARK_LEFT);
						v[i++] = (y - DARK_TOP) / (DARK_BOTTOM - DARK_TOP);
					}
				}
				return pixels.length / 2;
			}

			@Override
			public void draw() {
				super.draw();
				float k = Math.min(1, time / SHADOW_FADE);
				k = k * k * (3 - 2 * k);
				float strength = stageAlpha() * air;
				//the old one first, and the new one over it, so that it never gets brighter where both are
				if (usedBefore > 0 && k < 1) draw(ground, usedNow, usedBefore, 1, strength * (1 - k));
				if (usedNow > 0) draw(ground, 0, usedNow, 1, strength * k);
			}
		}

		/** Every now and then somebody looks up from far below, blinks once and is gone again. */
		private class Eyes extends Quads {

			private static final float OPEN = 2.6f, BLINK = 1.5f; //how long, and when they are closed for a moment

			private final Grid grid;
			private float x, y;
			private float time = -Random.Float(5, 8);

			Eyes(Grid grid) {
				super(2);
				this.grid = grid;
			}

			void move(float t) {
				if (time < 0 && time + t >= 0) {
					x = FEET_X + Random.Float(-0.045f, 0.045f);
					y = Random.Float(0.505f, 0.545f);
				}
				time += t;
				if (time > OPEN) time = -Random.Float(9, 16);
			}

			void place(float swayX, float swayY) {
				float size = PIXEL * 0.42f, near = grid.nearAt((x - FEET_X) / (16/9f * (tall ? TALL_PART : 1)) + 0.5f, y);
				for (int n = 0, i = 0; n < 2; n++) {
					for (int corner = 0; corner < 4; corner++) {
						float side = 3 * n + (corner == 1 || corner == 2 ? 1 : 0) - 2;
						v[i++] = align(px + (x + side * size - swayX / VIEW * near) * ph);
						v[i++] = align(py + (y + (corner >= 2 ? size : 0) + swayY / VIEW * near) * ph);
						v[i++] = 0.5f;
						v[i++] = 0.5f;
					}
				}
				changed();
			}

			@Override
			public void draw() {
				super.draw();
				if (time < 0 || time > BLINK && time < BLINK + 0.13f) return;
				float strength = Math.min(1, Math.min(4 * time, 4 * (OPEN - time)));
				draw(TextureCache.createSolid(0xFFC98A3A), 2, 0.55f * strength * stageAlpha() * air);
			}
		}

		/** Beams of light, which fall on the hero, so they don't move with what is behind them. */
		private class Beams extends Quads {

			private static final int COLUMNS = 20, ROWS = 20;

			private final SmartTexture picture;
			private final int[] cells = new int[COLUMNS * ROWS]; //those with light in them
			private int lit;
			private float left = Float.NaN, top; //where they were drawn the last time

			Beams(Pixmap map) {
				super(COLUMNS * ROWS);
				picture = texture(map, Texture.LINEAR);
				for (int i = 0; i < COLUMNS * ROWS; i++) {
					if (isLit(map, i % COLUMNS, i / COLUMNS, COLUMNS, ROWS)) cells[lit++] = i;
				}
			}

			void place() {
				float w = ph * 16/9f * (tall ? TALL_PART : 1), left = px + (ph * 16/9f - w) / 2;
				if (left == this.left && py == top) return;
				this.left = left;
				top = py;
				for (int n = 0, i = 0; n < lit; n++) {
					for (int corner = 0; corner < 4; corner++) {
						float u = (cells[n] % COLUMNS + (corner == 1 || corner == 2 ? 1 : 0)) / (float) COLUMNS;
						float r = (cells[n] / COLUMNS + (corner >= 2 ? 1 : 0)) / (float) ROWS;
						v[i++] = left + w * u;
						v[i++] = py + ph * r;
						v[i++] = u;
						v[i++] = r;
					}
				}
				changed();
			}

			@Override
			public void draw() {
				super.draw();
				//a torch doesn't change them, but clouds do
				float strength = 0.87f + (place.fire ? 0 : moving * (2 * light - 1.87f));
				Blending.setLightMode();
				draw(picture, lit, strength);
				Blending.setNormalMode();
			}
		}

		/** Things in the air, fainter the further they are from the focus, and in some places blurry. */
		private class Flakes extends Quads {

			private final SmartTexture flakes;
			private final int count, extra;
			private final float nearest, farthest;

			//for each flake: its place relative to the camera, and how it moves
			private final float[] cx, cy, z, speed, wind, phase;
			private final int[] row; //in the texture

			Flakes(SmartTexture flakes, int count, float nearest, float farthest, int extra) {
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
				row = new int[count];
				for (int i = 0; i < count; i++) {
					reset(i);
					cy[i] = Random.Float(-0.5f, 0.55f) * VIEW * z[i];
				}
			}

			private Air kind(int i) {
				return row[i] == 3 ? place.last : place.first;
			}

			private void reset(int i) {
				row[i] = Random.Int(place.shapes() > 0 ? 9 : 2) != 0 == place.shapes() > 0 ? 3 : Random.Int(3);
				z[i] = nearest * (float) Math.pow(farthest / nearest, Random.Float());
				float w = Math.min(16/9f, Camera.main.width / (float) Camera.main.height) * 1.15f;
				cx[i] = Random.Float(-0.5f, 0.5f) * w * VIEW * z[i];
				cy[i] = 0.54f * VIEW * z[i];
				phase[i] = Random.Float(6.28f);
				switch (kind(i)) {
					case SNOW: default:
						speed[i] = Random.Float(0.28f, 0.5f);
						wind[i] = Random.Float(0.03f, 0.14f);
						break;
					case EMBER:
						//up from the ground, most of them near the fire
						speed[i] = -Random.Float(0.35f, 0.75f);
						wind[i] = Random.Float(-0.06f, 0.06f);
						if (Random.Int(3) > 0) cx[i] = Random.Float(-1.7f, 1.7f);
						cy[i] = (Random.Float(0.1f, 2) - CAMERA_Z + z[i] * PITCH_SIN) / PITCH_COS;
						break;
					case DUST:
						speed[i] = Random.Float(-0.03f, 0.06f);
						wind[i] = Random.Float(-0.05f, 0.05f);
						cy[i] = Random.Float(-0.5f, 0.5f) * VIEW * z[i];
						break;
					case LEAF:
						speed[i] = Random.Float(0.35f, 0.6f);
						wind[i] = Random.Float(-0.16f, -0.04f);
						break;
					case PETAL:
						speed[i] = Random.Float(0.18f, 0.35f);
						wind[i] = Random.Float(0.14f, 0.32f);
						break;
				}
			}

			//dust is only seen while it is in the light
			private float shine(int i) {
				return (float) Math.sin(time * 0.6f + phase[i]);
			}

			void move(float t) {
				for (int i = 0; i < count; i++) {
					Air kind = kind(i);
					float wobble = kind == Air.LEAF ? 0.40f : kind == Air.EMBER ? 0.22f : kind == Air.DUST ? 0.04f : 0.10f;
					cy[i] -= speed[i] * t;
					cx[i] += (wind[i] + wobble * (float) Math.sin(time * (kind == Air.LEAF ? 1.3f : 0.7f) + phase[i])) * t;
					//out of the picture or down to the ground
					float edge = 0.55f * VIEW * z[i];
					boolean gone = CAMERA_Z + cy[i] * PITCH_COS - z[i] * PITCH_SIN < 0.08f || cy[i] < -edge || cy[i] > edge;
					if (gone && (kind != Air.DUST || shine(i) < 0)) reset(i);
				}
			}

			void place(float swayX) {
				for (int i = 0; i < count; i++) {
					Air kind = kind(i);
					float x = FEET_X + (cx[i] - swayX * (1 - z[i] / FOCUS)) / (VIEW * z[i]);
					float y = 0.5f - cy[i] / (VIEW * z[i]);

					float size = kind.size / 16f / (VIEW * z[i]);
					float blur = 0.10f * Math.abs(1 / z[i] - 1 / FOCUS);
					boolean sharp = blur < size * 0.7f || !place.discs();
					int strength = blur < size * 1.5f ? 3 : blur < size * 2.5f ? 2 : 1;
					if (!sharp) size += blur;

					int r = row[i];
					if (kind == Air.SNOW) {
						r = (int) GameMath.gate(0, 4 * place.warmth(x, y), 3);
					} else if (kind == Air.DUST) {
						strength = Math.min(strength, (int) Math.floor(4 * shine(i)));
					} else if (kind == Air.EMBER) {
						//they go out on their way up
						strength = Math.min(strength, (int) (5.5f * y + 0.6f * shine(i)));
					}

					//only over the picture, which doesn't fill a wide screen
					if (x < size / 2 || x > 16/9f - size / 2 || strength < 0) size = 0;
					quad(i, px + (x - size / 2) * ph, py + (y - size / 2) * ph, size * ph, sharp, Math.max(0, strength), r,
							kind == Air.LEAF || kind == Air.PETAL ? (int) (time * 1.4f + phase[i] * 2) % 4 : 0);
				}
			}

			/** One of the extra squares; a strength of -1 hides it. */
			void square(int i, float x, float y, float size, int strength) {
				quad(count + i, x, y, strength < 0 ? 0 : size, true, Math.max(0, strength), 0, 0);
			}

			//the texture has 4 strengths next to each other, first blurry, then sharp, in 4 rows.
			//leaves are mirrored in turn, so that they tumble
			private void quad(int i, float x, float y, float size, boolean sharp, int strength, int row, int turn) {
				x = align(x);
				y = align(y);
				float edge = sharp ? 8 : 0.5f;
				float u1 = (strength * 32 + (sharp ? 128 : 0) + edge) / 256f, u2 = u1 + (32 - 2 * edge) / 256f;
				float v1 = (row * 32 + edge) / 128f, v2 = v1 + (32 - 2 * edge) / 128f;
				if (turn == 1 || turn == 2) {
					float u = u1;
					u1 = u2;
					u2 = u;
				}
				if (turn >= 2) {
					float w = v1;
					v1 = v2;
					v2 = w;
				}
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
				draw(flakes, count + extra, air * stageAlpha());
			}
		}
	}
}
