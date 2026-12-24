package com.cramdungeon.light;

import com.watabou.glwrap.Uniform;
import com.watabou.noosa.NoosaScript;

/** Light that falls through a grate, or out of a lamp, and shows in the dusty air, in pixels as big as those of the map. */
public class BeamScript extends NoosaScript {

    final Uniform uNoise = uniform("uNoise"), uWay = uniform("uWay"), uTime = uniform("uTime"), uColor = uniform("uColor"), uFan = uniform("uFan");

    @Override
    protected String shader() {
        return
            "uniform mat4 uCamera;\n" +
            "attribute vec4 aXYZW;\n" +
            "attribute vec2 aUV;\n" +
            "varying vec2 vUV;\n" +
            "varying vec2 vMap;\n" +
            "void main() { gl_Position = uCamera * vec4(aXYZW.xy, 0, 1); vUV = aUV; vMap = aXYZW.xy; }\n" +
            "//\n" +
            LitScript.PRECISION +
            "varying vec2 vUV;\n" +
            "varying vec2 vMap;\n" +
            "uniform sampler2D uTex, uNoise;\n" +
            "uniform vec4 uWay;\n" + //across the beam, and where it stands
            "uniform vec3 uFan;\n" + //for a lamp: how high it is, how far it swings, and how wide its light is
            "uniform float uTime;\n" +
            "uniform vec3 uColor;\n" +
            "void main() {\n" +
            "  vec2 from = floor(vMap) - uWay.zw;\n" +
            "  float across = uFan.x > 0. ? floor((from.x - uFan.y) / max(6., uFan.x + from.y) * uFan.z) : floor(dot(from, uWay.xy));\n" +
            "  float a = texture2D(uNoise, vec2(across * 1.7 + uWay.z, uTime * .9 + uWay.w) / 64.).r;\n" +
            "  float b = texture2D(uNoise, vec2(across * .55 - uTime * .35, uWay.w + 9.) / 64.).g;\n" +
            "  gl_FragColor = vec4(uColor * texture2D(uTex, vUV).r * (.18 + 1.5 * a * a + .5 * b), 1.);\n" +
            "}\n";
    }
}
