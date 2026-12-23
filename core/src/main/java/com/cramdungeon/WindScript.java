package com.cramdungeon;

import com.badlogic.gdx.Gdx;
import com.watabou.glscripts.Script;
import com.watabou.glwrap.Attribute;
import com.watabou.glwrap.Quad;
import com.watabou.glwrap.Uniform;
import com.watabou.glwrap.Vertexbuffer;
import com.watabou.noosa.Camera;
import com.watabou.noosa.Game;
import com.watabou.noosa.NoosaScript;
import com.watabou.utils.DeviceCompat;
import com.watabou.utils.Point;

/**
 * Draws the things of a splash art that move by themselves: plants in the wind, and books in
 * the air. Where they are is worked out by the graphics chip, so that hundreds of them are no
 * work for the phone's processor. Their squares stay sharp while they move by less than a pixel.
 */
public class WindScript extends Script {

	/** How many numbers there are for each corner. */
	static final int CORNER = 11;

	/** Everything repeats after this many seconds, so that the numbers never get too big. */
	static final float LOOP = 96;

	private final Uniform uCamera, uPlace, uMove, uTexel, uColor;
	private final Attribute aPlace, aSquare, aWind;

	public WindScript() {
		super();
		compile(SHADER);

		uCamera	= uniform("uCamera");
		uPlace	= uniform("uPlace");
		uMove	= uniform("uMove");
		uTexel	= uniform("uTexel");
		uColor	= uniform("uColor");
		aPlace	= attribute("aPlace");
		aSquare	= attribute("aSquare");
		aWind	= attribute("aWind");
	}

	static WindScript get() {
		return Script.use(WindScript.class);
	}

	/** Where the picture is: its left side, top and height. */
	void place(Camera camera, float x, float y, float height) {
		uCamera.valueM4(camera.matrix);
		uPlace.value4f(x, y, height, height * camera.zoom);
	}

	/**
	 * What sticks out of this part of the screen isn't drawn. NoosaScript sets its own one when
	 * it gets a camera, see {@link NoosaScript#resetCamera()}.
	 */
	void clip(Camera camera, float left, float top, float right, float bottom) {
		Point from = camera.cameraToScreen(left, top), to = camera.cameraToScreen(right, bottom);
		int x = Math.max(from.x, camera.x), y = Math.max(from.y, camera.y);
		int w = Math.max(0, Math.min(to.x, camera.x + (int) camera.screenWidth()) - x);
		int h = Math.max(0, Math.min(to.y, camera.y + (int) camera.screenHeight()) - y);
		float scaleX = DeviceCompat.getRealPixelScaleX(), scaleY = DeviceCompat.getRealPixelScaleY();
		Gdx.gl20.glEnable(Gdx.gl20.GL_SCISSOR_TEST);
		Gdx.gl20.glScissor(Math.round(x * scaleX), Math.round((Game.height - h - y) * scaleY),
				Math.round(w * scaleX), Math.round(h * scaleY));
	}

	/** Where the camera of the scene is, how strong the wind is, and the time in seconds. */
	void move(float swayX, float swayY, float wind, float time) {
		uMove.value4f(swayX, swayY, wind, time / LOOP * 6.2831853f);
	}

	void draw(Vertexbuffer buffer, int count, int width, int height, float alpha) {
		uTexel.value2f(1f / width, 1f / height);
		uColor.value4f(NoosaScript.brightnessMulti, NoosaScript.brightnessMulti, NoosaScript.brightnessMulti, alpha);

		buffer.updateGLData();
		buffer.bind();
		aPlace.enable();
		aSquare.enable();
		aWind.enable();
		aPlace.vertexBuffer(4, CORNER, 0);
		aSquare.vertexBuffer(4, CORNER, 4);
		aWind.vertexBuffer(3, CORNER, 8);
		buffer.release();

		Gdx.gl20.glDrawElements(Gdx.gl20.GL_TRIANGLES, Quad.SIZE * count, Gdx.gl20.GL_UNSIGNED_SHORT, 0);

		//the next script has its own ones
		aPlace.disable();
		aSquare.disable();
		aWind.disable();
		Script.unuse();
	}

	private static final String SHADER =

		//aPlace: x, y, how near it is, how far the wind moves it to the side
		//aSquare: where it is in the texture, how big a square is, and how blurry its edges are
		//aWind: when the wind gets there, how far it floats up and down, and how often. That is 0
		//if only the wind moves it, and less if it hides now and then
		"uniform mat4 uCamera;\n" +
		"uniform vec4 uPlace;\n" +
		"uniform vec4 uMove;\n" +
		"uniform vec2 uTexel;\n" +
		"attribute vec4 aPlace;\n" +
		"attribute vec4 aSquare;\n" +
		"attribute vec3 aWind;\n" +
		"varying vec3 vSquare;\n" +
		"varying vec2 vUV;\n" +
		"void main() {\n" +
		//slow waves, and a gust now and then
		"  float wind = 0.5 * sin(20.0 * uMove.w - aWind.x) + 0.26 * sin(37.0 * uMove.w - 1.7 * aWind.x)\n" +
		"    + 0.35 * sin(6.0 * uMove.w - 0.4 * aWind.x) + 0.2;\n" +
		"  if (aWind.z > 0.5) wind = sin(aWind.z * uMove.w + aWind.x);\n" +
		"  float up = sin(abs(aWind.z) * uMove.w + 2.3 * aWind.x);\n" +
		//down and to the left now and then
		"  if (aWind.z < -0.5) wind = up = -clamp(18.0 * up - 16.0, 0.0, 1.0);\n" +
		"  float x = aPlace.x - uMove.x * aPlace.z + uMove.z * aPlace.w * wind;\n" +
		"  float y = aPlace.y + uMove.y * aPlace.z - uMove.z * aWind.y * up;\n" +
		"  gl_Position = uCamera * vec4(uPlace.xy + uPlace.z * vec2(x, y), 0.0, 1.0);\n" +
		"  vUV = aSquare.xy * uTexel;\n" +
		//sharp edges are one point of the screen wide, so that they move smoothly
		"  vSquare = vec3(aSquare.xy, 1.0 / max(aSquare.w, 1.0 / max(1.0, aSquare.z * uPlace.w)));\n" +
		"}\n" +

		//this symbol separates the vertex and fragment shaders (see Script.compile)
		"//\n" +

		"#ifdef GL_ES\n" +
		"  #ifdef GL_FRAGMENT_PRECISION_HIGH\n" +
		"    precision highp float;\n" +
		"  #else\n" +
		"    precision mediump float;\n" +
		"    #define ROUGH\n" +
		"  #endif\n" +
		"#endif\n" +
		"varying vec3 vSquare;\n" +
		"varying vec2 vUV;\n" +
		"uniform sampler2D uTex;\n" +
		"#ifndef ROUGH\n" +
		"  uniform vec2 uTexel;\n" +
		"#endif\n" +
		"uniform vec4 uColor;\n" +
		"void main() {\n" +
		"#ifdef ROUGH\n" +
		//the numbers aren't exact enough on very old phones: a bit blurrier there
		"  gl_FragColor = texture2D(uTex, vUV) * uColor;\n" +
		"#else\n" +
		"  vec2 square = floor(vSquare.xy - 0.5);\n" +
		"  vec2 part = clamp((vSquare.xy - 1.0 - square) * vSquare.z + 0.5, 0.0, 1.0);\n" +
		"  gl_FragColor = texture2D(uTex, (square + part + 0.5) * uTexel) * uColor;\n" +
		"#endif\n" +
		"}\n";
}
