package com.cramdungeon.oni;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.watabou.glscripts.Script;
import com.watabou.gltextures.SmartTexture;
import com.watabou.gltextures.TextureCache;
import com.watabou.glwrap.Blending;
import com.watabou.glwrap.Texture;
import com.watabou.glwrap.Uniform;
import com.watabou.glwrap.Vertexbuffer;
import com.watabou.noosa.Camera;
import com.watabou.noosa.Game;
import com.watabou.noosa.Group;
import com.watabou.noosa.Image;
import com.watabou.noosa.NoosaScript;
import com.watabou.utils.GameMath;
import com.watabou.utils.Random;

/**
 * The Oni's splash art: a small 3D scene that moves. The old house is a picture rendered
 * once with its lights on and once with only the moon, so that the lights can flicker, and
 * a third picture says how far away everything is, so that the camera can sway a little.
 * She, her ball, the moonbeams and the snow are drawn live on top of it.
 *
 * It covers the same place as the class's plain splash art, which stays visible underneath
 * until everything is loaded, and for good if a device can't show this.
 */
public class OniScene extends Group {

	private static final String DIR = "splashes/oni/";

	//where things are in the picture, from the scene's 3D camera. 0,0 is its top left, 1 its height
	private static final float FEET_X   = 0.5f * 16/9f, FEET_Y = 0.83196f;
	private static final float BALL_X   = 0.98343f, BALL_Y = 0.83802f;
	private static final float PIXEL    = 0.0076459f; //one of her pixels
	private static final float FOCUS    = 10.483f; //how far away she is
	private static final float BEAM_X   = 0.41889f, BEAM_W = 0.64f, BEAM_H = 0.86f; //the moonbeams' picture
	private static final float VIEW     = 0.7798f;         //height of the picture, one unit away
	private static final float PITCH_SIN = 0.1547f, PITCH_COS = 0.9880f, CAMERA_Z = 4.4f;

	//the part of the picture's width that the upright pictures show
	private static final float TALL_PART = 1312/3640f;

	private static final int HER_W = 44, HER_H = 30, HER_FEET_X = 28, HER_FEET_Y = 24;
	private static final int BALL_SIZE = 11;

	//same rhythm as her idle animation in the dungeon
	private static final int[] IDLE = {0, 0, 0, 1, 0, 0, 1, 1};

	private float px, py, ph; //the picture's place and height on the screen
	private float alpha, brightness = 1;
	private float time;

	private float flicker = 1, flickerGoal = 1, flickerDelay;
	private float windows = 1;
	private float swayX, swayY;

	private volatile Pixmap[] loaded;
	private volatile boolean gone;
	private boolean loading, failed, tall;

	private Backdrop backdrop;
	private Image[] beams;
	private Image her, herWarm, ball, ballWarm;
	private Group farSnow, nearSnow;
	private Flake[] breath;
	private float breathDelay = 2, hopDelay = 4, hop = -1;

	/** True once it can be drawn. */
	public boolean ready() {
		return backdrop != null && !failed;
	}

	/** How much of it is visible, 0 to 1. */
	public float showing() {
		return alpha;
	}

	/** Loads the pictures in the background, as they are too big to do it between two frames. */
	public void load() {
		if (loading) return;
		loading = true;
		tall = Camera.main.width / (float) Camera.main.height < TALL_PART * 16/9f * 0.97f;
		final String name = DIR + (tall ? "tall" : "wide");
		Thread t = new Thread("oni scene") {
			@Override
			public void run() {
				Pixmap[] maps = new Pixmap[5];
				try {
					String[] files = {name + ".jpg", name + "_moon.jpg", name + "_depth.png", DIR + "her.png", DIR + "beams.png"};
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
		t.start();
	}

	private static void dispose(Pixmap[] maps) {
		for (Pixmap m : maps) if (m != null) m.dispose();
	}

	/** Shows it at the same place as the plain picture. */
	public void show(Image plain, float alpha) {
		px = plain.x;
		py = plain.y;
		ph = plain.height();
		brightness = plain.rm;
		this.alpha = GameMath.gate(0, alpha, 1);
		if (this.alpha > 0) load();
		if (loaded != null && !failed && backdrop == null) build();
		visible = this.alpha > 0 && ready();
	}

	private SmartTexture texture(Pixmap map, int filter) {
		SmartTexture tx = TextureCache.get(map);
		tx.filter(filter, filter);
		tx.wrap(Texture.CLAMP, Texture.CLAMP);
		return tx;
	}

	private void build() {
		try {
			SmartTexture people = texture(loaded[3], Texture.NEAREST);
			SmartTexture light = texture(loaded[4], Texture.LINEAR);

			add(backdrop = new Backdrop(texture(loaded[0], Texture.LINEAR), texture(loaded[1], Texture.LINEAR), texture(loaded[2], Texture.LINEAR)));

			beams = new Image[3];
			for (int i = 0; i < beams.length; i++) {
				//the last one is the main beam again, faintly in front of her
				beams[i] = new Light(light, i == 1 ? 256 : 0, 0, 256, 512);
				if (i < 2) add(beams[i]);
			}
			add(farSnow = new Group());

			ball = new Image(people, 2 * HER_W, 0, BALL_SIZE, BALL_SIZE);
			ballWarm = new Image(people, 2 * HER_W, BALL_SIZE, BALL_SIZE, BALL_SIZE);
			her = new Image(people, 0, 0, HER_W, HER_H);
			herWarm = new Image(people, 0, HER_H, HER_W, HER_H);
			ball.originToCenter();
			ballWarm.originToCenter();
			add(her);
			add(herWarm);
			add(ball);
			add(ballWarm);
			add(beams[2]);

			breath = new Flake[3];
			for (int i = 0; i < breath.length; i++) {
				breath[i] = new Flake(light);
				breath[i].am = 0;
				add(breath[i]);
			}
			add(nearSnow = new Group());
			for (int i = 0; i < 64; i++) {
				Flake f = new Flake(light);
				f.reset(true);
				(f.z < FOCUS ? nearSnow : farSnow).add(f);
			}

			//it may be drawn before its next update
			super.update();
			place(0);
		} catch (Throwable e) {
			failed = true;
			Game.reportException(e);
		}
	}

	@Override
	public synchronized void update() {
		if (!visible || !ready()) return;

		float t = Math.min(Game.elapsed, 0.1f);
		time += t;

		//firelight: restless around the door, calmer behind the paper windows
		flickerDelay -= t;
		if (flickerDelay <= 0) {
			flickerDelay = Random.Float(0.04f, 0.16f);
			flickerGoal = Random.Float() < 0.06f ? Random.Float(0.55f, 0.7f) : Random.Float(0.80f, 1f);
		}
		flicker += (flickerGoal - flicker) * Math.min(1, t * 14);
		windows = 0.93f + 0.04f * (float) Math.sin(time * 2.3f) + 0.03f * (float) Math.sin(time * 5.9f + 1);

		swayX = 0.10f * (float) Math.sin(time * 0.42f);
		swayY = 0.03f * (float) Math.sin(time * 0.31f + 1);

		if (hop >= 0) {
			hop += t / 0.55f;
			if (hop >= 1) {
				hop = -1;
				hopDelay = Random.Float(5, 11);
			}
		} else if ((hopDelay -= t) <= 0) {
			hop = 0;
			ball.angle += 90;
			ballWarm.angle = ball.angle;
		}

		super.update();
		place(t);
	}

	private void place(float t) {
		float zoom = Camera.main.zoom;
		//whole screen pixels, so that her squares are all the same size
		float p = Math.max(1, Math.round(PIXEL * ph * zoom)) / zoom;

		int frame = IDLE[(int) time % IDLE.length];
		her.frame(frame * HER_W, 0, HER_W, HER_H);
		herWarm.frame(frame * HER_W, HER_H, HER_W, HER_H);
		put(her, herWarm, p, px + FEET_X * ph - HER_FEET_X * p, py + FEET_Y * ph - HER_FEET_Y * p);

		float up = hop < 0 ? 0 : hop < 0.7f ? 4 * parabola(hop / 0.7f) : parabola((hop - 0.7f) / 0.3f);
		put(ball, ballWarm, p, px + BALL_X * ph - 5.5f * p, py + BALL_Y * ph - (9 + Math.round(up)) * p);

		for (int i = 0; i < beams.length; i++) {
			Image b = beams[i];
			b.scale.set(BEAM_W * ph / 256f, BEAM_H * ph / 512f);
			b.x = px + BEAM_X * ph;
			b.y = py;
			float slow = 0.88f + 0.12f * (float) Math.sin(time * 0.5f + i % 2 * 2);
			b.am = alpha * slow * (i == 2 ? 0.10f : 0.40f);
		}

		breathDelay -= t;
		if (breathDelay <= 0) {
			breathDelay = 4;
			for (int i = 0; i < breath.length; i++) breath[i].age = -0.18f * i;
		}
		for (int i = 0; i < breath.length; i++) {
			Flake b = breath[i];
			b.age += t;
			boolean on = b.age > 0 && b.age < 1.6f;
			b.am = on ? alpha * 0.55f * (1 - b.age / 1.6f) : 0;
			b.scale.set(p / b.width);
			//from her mouth to the right, in whole pixels
			b.x = her.x + (HER_FEET_X + 2 + Math.round(b.age * 3.4f + i)) * p;
			b.y = her.y + (16 - Math.round(b.age * 1.8f + i * 0.5f)) * p;
		}
	}

	private static float parabola(float x) {
		return 4 * x * (1 - x);
	}

	private void put(Image cold, Image warm, float scale, float x, float y) {
		cold.scale.set(scale);
		warm.scale.set(scale);
		//they are scaled around their origin, which the ball turns around
		cold.x = warm.x = align(x) + cold.origin.x * (scale - 1);
		cold.y = warm.y = align(y) + cold.origin.y * (scale - 1);
		cold.am = alpha;
		//drawn over the cold one: how much of the door's light she gets
		warm.am = alpha * flicker;
		cold.rm = cold.gm = cold.bm = warm.rm = warm.gm = warm.bm = brightness;
	}

	private static float align(float v) {
		return Math.round(v * Camera.main.zoom) / Camera.main.zoom;
	}

	@Override
	public synchronized void destroy() {
		super.destroy();
		gone = true;
		if (loaded != null) {
			//these are big, so they shouldn't stay in memory during the game
			for (Pixmap m : loaded) {
				if (TextureCache.contains(m)) TextureCache.remove(m);
				else m.dispose();
			}
			loaded = null;
		}
	}

	/** Adds to what is behind it instead of covering it. */
	private static class Light extends Image {

		Light(SmartTexture tx, int left, int top, int w, int h) {
			super(tx, left, top, w, h);
		}

		@Override
		public void draw() {
			Blending.setLightMode();
			super.draw();
			Blending.setNormalMode();
		}
	}

	/** Snow: squares of her pixel size near her, bigger and blurry the further they are from the focus. */
	private class Flake extends Image {

		private float cx, cy, z; //relative to the camera
		private float fall, wind, phase;
		private float strength; //of a snowflake
		private float age;      //of her breath

		Flake(SmartTexture light) {
			super(light);
			square(true);
		}

		private void square(boolean sharp) {
			if (sharp) frame(516, 4, 8, 8);
			else frame(512, 16, 64, 64);
		}

		void reset(boolean anywhere) {
			z = (float) Math.exp(Random.Float(1.4f, 2.75f)); //4 to 15.6
			float w = Math.min(16/9f, Camera.main.width / (float) Camera.main.height) * 1.15f;
			cx = Random.Float(-0.5f, 0.5f) * w * VIEW * z;
			cy = (anywhere ? Random.Float(-0.5f, 0.55f) : 0.54f) * VIEW * z;
			fall = Random.Float(0.45f, 0.8f);
			wind = Random.Float(0.05f, 0.25f);
			phase = Random.Float(6.28f);

			float size = 0.6f / 16f / (VIEW * z);
			float blur = 0.10f * Math.abs(1 / z - 1 / FOCUS);
			boolean sharp = blur < size * 0.7f;
			square(sharp);
			float d = sharp ? size : size + blur;
			width = height = d;
			updateVertices();
			strength = sharp ? 0.8f : Math.min(0.32f, 0.75f * (float) Math.pow(size / d, 1.2));
			gm = 0.85f;
			bm = 1;
			rm = 0.72f;
		}

		@Override
		public void update() {
			if (parent != farSnow && parent != nearSnow) return;
			float t = Math.min(Game.elapsed, 0.1f);
			cy -= fall * t;
			cx += (wind + 0.18f * (float) Math.sin(time * 1.1f + phase)) * t;
			//down to the ground
			if (CAMERA_Z + cy * PITCH_COS - z * PITCH_SIN < 0.2f || cy < -0.55f * VIEW * z) reset(false);

			float u = FEET_X + (cx - swayX * (1 - z / FOCUS)) / (VIEW * z);
			float v = 0.5f - cy / (VIEW * z);
			scale.set(ph);
			x = align(px + (u - width / 2) * ph);
			y = align(py + (v - height / 2) * ph);

			//those in front of the door catch its light
			float warm = GameMath.gate(0, 1.3f - (float) Math.hypot((u - FEET_X) / 0.22f, (v - 0.52f) / 0.12f), 1) * flicker;
			rm = 0.72f + 0.28f * warm;
			gm = 0.85f - 0.20f * warm;
			bm = 1 - 0.65f * warm;
			//only over the picture, which doesn't fill a wide screen
			boolean inside = u > width / 2 && u < 16/9f - width / 2;
			am = inside ? alpha * strength : 0;
		}
	}

	private class Backdrop extends Image {

		private final SmartTexture moon, depth;

		Backdrop(SmartTexture lit, SmartTexture moon, SmartTexture depth) {
			super(lit);
			this.moon = moon;
			this.depth = depth;
		}

		@Override
		public void draw() {
			float part = part();
			float full = ph * 16/9f;
			scale.set(full * part / width, ph / height);
			x = px + full * (1 - part) / 2;
			y = py;
			am = alpha;
			rm = gm = bm = brightness;

			//the texture units of the other two pictures
			Texture.activate(1);
			Texture.clear();
			moon.bind();
			Texture.activate(2);
			Texture.clear();
			depth.bind();
			Texture.activate(0);
			Texture.clear();

			if (scriptWorks == null) {
				try {
					scriptWorks = Script.use(SceneScript.class).uFlicker.location() != -1;
				} catch (Throwable e) {
					scriptWorks = false;
					Game.reportException(e);
				}
				if (!scriptWorks) Script.unuse();
			}
			if (!scriptWorks) {
				super.draw(); //just the picture then
				return;
			}
			SceneScript script = Script.use(SceneScript.class);
			script.pictures();
			drawWith(script);
			NoosaScript.get();
		}

		private void drawWith(SceneScript script) {
			updateMatrix();
			if (dirty || buffer == null) {
				((java.nio.Buffer) verticesBuffer).position(0);
				verticesBuffer.put(vertices);
				if (buffer == null) buffer = new Vertexbuffer(verticesBuffer);
				else buffer.updateVertices(verticesBuffer);
				dirty = false;
			}
			texture.bind();
			script.resetCamera();
			script.camera(camera());
			script.uModel.valueM4(matrix);
			script.lighting(rm, gm, bm, am, 0, 0, 0, 0);
			script.uFlicker.value4f(flicker, windows, 0, 0);
			//sideways in parts of the picture's width, up and down in parts of its height
			script.uSway.value2f(swayX * 1.283f / (16/9f) / part(), -swayY * 1.283f);
			float left = GameMath.gate(0, (Camera.main.scroll.x - x) / width(), 1);
			float right = GameMath.gate(0, (Camera.main.scroll.x + Camera.main.width - x) / width(), 1);
			script.uView.value4f(left, Math.max(0.01f, right - left), part(), 0);
			script.drawQuad(buffer);
		}

		private float part() {
			return tall ? TALL_PART : 1;
		}
	}

	private static Boolean scriptWorks; //null until it was tried

	/** Mixes the two pictures by how bright the lights are, seen from a slightly moved camera. */
	public static class SceneScript extends NoosaScript {

		final Uniform uMoon, uDepth, uFlicker, uSway, uView;

		public SceneScript() {
			uMoon = uniform("uMoon");
			uDepth = uniform("uDepth");
			uFlicker = uniform("uFlicker");
			uSway = uniform("uSway");
			uView = uniform("uView");
		}

		//which texture unit each picture is in
		void pictures() {
			Gdx.gl.glUniform1i(uMoon.location(), 1);
			Gdx.gl.glUniform1i(uDepth.location(), 2);
			Gdx.gl.glUniform1i(uTex.location(), 0);
		}

		@Override
		protected String shader() {
			return SHADER;
		}

		private static final String SHADER =
			"uniform mat4 uCamera;\n" +
			"uniform mat4 uModel;\n" +
			"attribute vec4 aXYZW;\n" +
			"attribute vec2 aUV;\n" +
			"varying vec2 vUV;\n" +
			"void main() {\n" +
			"  gl_Position = uCamera * uModel * aXYZW;\n" +
			"  vUV = aUV;\n" +
			"}\n" +
			"//\n" +
			"#ifdef GL_ES\n" +
			"  #ifdef GL_FRAGMENT_PRECISION_HIGH\n" +
			"    precision highp float;\n" +
			"  #else\n" +
			"    precision mediump float;\n" +
			"  #endif\n" +
			"#endif\n" +
			"varying vec2 vUV;\n" +
			"uniform sampler2D uTex;\n" +
			"uniform sampler2D uMoon;\n" +
			"uniform sampler2D uDepth;\n" +
			"uniform vec4 uColorM;\n" +
			"uniform vec4 uColorA;\n" +
			"uniform vec4 uFlicker;\n" +
			"uniform vec2 uSway;\n" +
			"uniform vec4 uView;\n" +
			"void main() {\n" +
			"  float closer = ( texture2D( uDepth, vUV ).r - 0.5 ) * 0.25;\n" +
			"  vec2 uv = clamp( vUV + uSway * closer, 0.001, 0.999 );\n" +
			"  vec3 lit = texture2D( uTex, uv ).rgb;\n" +
			"  vec3 moon = texture2D( uMoon, uv ).rgb;\n" +
			"  float side = smoothstep( 0.05, 0.12, abs( vUV.x - 0.5 ) * uView.z );\n" +
			"  float f = mix( uFlicker.x, uFlicker.y, side );\n" +
			"  vec3 c = moon + ( lit - moon ) * f;\n" +
			"  vec2 s = vec2( ( vUV.x - uView.x ) / uView.y - 0.5, vUV.y - 0.6 ) * vec2( 1.515, 1.43 );\n" +
			"  c *= 1.0 - 0.42 * min( dot( s, s ), 1.3 );\n" +
			//a trace of noise, as the dark sky would show stripes otherwise
			"  c += ( fract( 52.98 * fract( dot( gl_FragCoord.xy, vec2( 0.0671, 0.00584 ) ) ) ) - 0.5 ) / 200.0;\n" +
			"  gl_FragColor = vec4( c, 1.0 ) * uColorM + uColorA;\n" +
			"}\n";
	}
}
