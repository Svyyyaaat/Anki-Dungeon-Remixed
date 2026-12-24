package com.cramdungeon.light;

import com.watabou.glwrap.Uniform;
import com.watabou.noosa.NoosaScript;

/** Draws tiles, and whatever lies on them, in the light that falls there. */
public class LitScript extends NoosaScript {

    private final Uniform uLight = uniform("uLight"), uView = uniform("uView"), uShade = uniform("uShade"), uBright = uniform("uBright");

    /** The part of the map that {@code uLight} shows: left, top, and 1 / its size, in pixels. */
    void view(float left, float top, float width, float height, RegionLight region) {
        uTex.value1i(0);
        uLight.value1i(1);
        uView.value4f(left, top, 1 / width, 1 / height);
        uShade.value3f(region.shade[0], region.shade[1], region.shade[2]);
        uBright.value3f(region.bright[0], region.bright[1], region.bright[2]);
    }

    //positions on the map need more precision than colors do
    static final String PRECISION =
            "#ifdef GL_ES\n" +
            "  #ifdef GL_FRAGMENT_PRECISION_HIGH\n" +
            "    precision highp float;\n" +
            "  #else\n" +
            "    precision mediump float;\n" +
            "  #endif\n" +
            "#endif\n";

    static final String VERTEX =
            "uniform mat4 uCamera;\n" +
            "uniform mat4 uModel;\n" +
            "uniform vec4 uView;\n" +
            "attribute vec4 aXYZW;\n" +
            "attribute vec2 aUV;\n" +
            "varying vec2 vUV;\n" +
            "varying vec2 vLight;\n" +
            "void main() {\n" +
            "  vec4 place = uModel * aXYZW;\n" +
            "  gl_Position = uCamera * place;\n" +
            "  vUV = aUV;\n" +
            "  vLight = (place.xy - uView.xy) * uView.zw;\n" +
            "}\n" +
            "//\n";

    /** Bright light doesn't just turn white, and dark places are a little colder than bright ones. */
    static final String TONE =
            "uniform vec3 uShade;\n" +
            "uniform vec3 uBright;\n" +
            "vec3 tone(vec3 c) {\n" +
            "  c *= 1.95;\n" +
            "  c = c * (1. + c * .12) / (1. + c * .62);\n" +
            "  float l = dot(c, vec3(.3, .55, .15));\n" +
            "  c = mix(vec3(l), c, 1.16) * mix(uShade, uBright, smoothstep(0., .55, l));\n" +
            "  return pow(max(c, 0.), vec3(.88));\n" +
            "}\n";

    @Override
    protected String shader() {
        return VERTEX + PRECISION +
            "varying vec2 vUV;\n" +
            "varying vec2 vLight;\n" +
            "uniform sampler2D uTex;\n" +
            "uniform sampler2D uLight;\n" +
            "uniform vec4 uColorM;\n" +
            "uniform vec4 uColorA;\n" +
            TONE +
            "void main() {\n" +
            "  vec4 c = texture2D(uTex, vUV) * uColorM;\n" +
            "  vec3 light = texture2D(uLight, vLight).rgb;\n" +
            "  gl_FragColor = vec4(tone(c.rgb * light * light * 4.), c.a) + uColorA;\n" +
            "}\n";
    }
}
