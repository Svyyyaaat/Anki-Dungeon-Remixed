package com.cramdungeon.light;

import com.watabou.glwrap.Uniform;
import com.watabou.noosa.NoosaScript;

/**
 * The shadow of someone upright: from each place on the ground and the walls, is their outline between it and
 * the lamp? This way shadows start at the feet, get longer away from the lamp, and climb up walls.
 */
public class ShadowScript extends NoosaScript {

    final Uniform uKinds = uniform("uKinds"), uOrigin = uniform("uOrigin"), uSize = uniform("uSize"), uView = uniform("uView"),
            uFeet = uniform("uFeet"), uFrom = uniform("uFrom"), uBox = uniform("uBox"), uFrame = uniform("uFrame"), uChannel = uniform("uChannel");

    @Override
    protected String shader() {
        return
            "uniform vec4 uView;\n" + //left, top, 1 / size of the part of the map that is drawn
            "attribute vec4 aXYZW;\n" +
            "attribute vec2 aUV;\n" +
            "varying vec2 vUV;\n" +
            "void main() { gl_Position = vec4((aXYZW.xy - uView.xy) * uView.zw * 2. - 1., 0, 1); vUV = aUV; }\n" +
            "//\n" +
            LitScript.PRECISION +
            "varying vec2 vUV;\n" +
            "uniform sampler2D uTex;\n" +
            "uniform vec2 uFeet;\n" + //in tiles
            "uniform vec4 uFrom;\n" + //where the lamp is, or the way to it if the last one is 1
            "uniform vec4 uBox;\n" +  //the picture around the feet: left, bottom, size, in pixels
            "uniform vec4 uFrame;\n" +
            "uniform vec4 uChannel;\n" +
            ComposeScript.PLACE +
            "void main() {\n" +
            "  place();\n" +
            "  if (edge) discard;\n" +
            "  vec2 e = (P.xz - uFeet) * vec2(1., 1.6);\n" +
            "  float under = N.y > .5 ? step(length(e), .34) * .5 : 0.;\n" +
            "  vec3 L = uFrom.w > .5 ? P + uFrom.xyz * 9. : uFrom.xyz;\n" +
            "  vec3 D = L - P;\n" +
            "  vec2 n = normalize(uFrom.w > .5 ? uFrom.xz : uFrom.xz - uFeet);\n" +
            "  float t = dot(uFeet - P.xz, n) / dot(D.xz, n);\n" +
            "  float s = 0.;\n" +
            "  if (t > -.02 && t < 1.) {\n" +
            "    vec3 h = P + D * t;\n" +
            "    vec2 across = vec2(n.y, -n.x);\n" +
            "    if (n.y < 0.) across = -across;\n" +
            "    vec2 a = vec2(dot(h.xz - uFeet, across) * 16. - uBox.x, h.y * 16. - uBox.y) / uBox.zw;\n" +
            "    if (a.x > 0. && a.y > 0. && a.x < 1. && a.y < 1.) s = step(.5, texture2D(uTex, vec2(mix(uFrame.x, uFrame.z, a.x), mix(uFrame.w, uFrame.y, a.y))).a);\n" +
            "    s *= 1. - smoothstep(1.1, 3., distance(P.xz, uFeet));\n" +
            "  }\n" +
            "  gl_FragColor = vec4(uChannel.rgb * s, under * uChannel.a);\n" +
            "}\n";
    }
}
