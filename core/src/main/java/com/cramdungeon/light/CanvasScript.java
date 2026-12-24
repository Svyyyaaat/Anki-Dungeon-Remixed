package com.cramdungeon.light;

import com.watabou.noosa.Camera;
import com.watabou.noosa.NoosaScript;
import com.watabou.glwrap.Uniform;

/** Draws like the game always does, but into a picture where each pixel of the map is one point. */
public class CanvasScript extends NoosaScript {

    private static final float[] canvas = new float[4];
    private static int version;

    private final Uniform uCanvas = uniform("uCanvas");
    private int last;

    /** What part of the map the picture shows. */
    static void view(View view) {
        canvas[0] = 2f / view.width;
        canvas[1] = 2f / view.height;
        canvas[2] = -1 - view.x * canvas[0];
        canvas[3] = -1 - view.y * canvas[1];
        version++;
    }

    @Override
    public void camera(Camera camera) {
        if (last == version) return;
        last = version;
        uCanvas.value4f(canvas[0], canvas[1], canvas[2], canvas[3]);
        prepare();
    }

    /** Called once for each frame. */
    protected void prepare() {
    }

    //brightness is a matter of the screen
    @Override
    public void lighting(float rm, float gm, float bm, float am, float ra, float ga, float ba, float aa) {
        uColorM.value4f(rm, gm, bm, am);
        uColorA.value4f(ra, ga, ba, aa);
    }

    static final String VERTEX =
            "uniform vec4 uCanvas;\n" +
            "uniform mat4 uModel;\n" +
            "attribute vec4 aXYZW;\n" +
            "attribute vec2 aUV;\n" +
            "varying vec2 vUV;\n" +
            "varying vec2 vMap;\n" +
            "void main() {\n" +
            "  vMap = (uModel * aXYZW).xy;\n" +
            "  gl_Position = vec4(vMap * uCanvas.xy + uCanvas.zw, 0, 1);\n" +
            "  vUV = aUV;\n" +
            "}\n" +
            "//\n";

    @Override
    protected String shader() {
        return VERTEX +
            "#ifdef GL_ES\n" +
            "  precision mediump float;\n" +
            "#endif\n" +
            "varying vec2 vUV;\n" +
            "uniform sampler2D uTex;\n" +
            "uniform vec4 uColorM;\n" +
            "uniform vec4 uColorA;\n" +
            "void main() {\n" +
            "  gl_FragColor = texture2D(uTex, vUV) * uColorM + uColorA;\n" +
            "}\n";
    }
}
