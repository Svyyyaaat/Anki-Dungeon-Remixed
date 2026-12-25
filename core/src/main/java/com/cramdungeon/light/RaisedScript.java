package com.cramdungeon.light;

import com.watabou.glwrap.Uniform;
import com.watabou.noosa.NoosaScript;

/** Puts the light on what is drawn above the characters: walls, and the tips of high grass. */
public class RaisedScript extends NoosaScript {

    final Uniform uLayers = uniform("uLayers"), uLight = uniform("uLight"), uPixel = uniform("uPixel"), uOffset = uniform("uOffset"),
            uShade = uniform("uShade"), uBright = uniform("uBright"), uPast = uniform("uPast"),
            uMood = uniform("uMood"), uCalm = uniform("uCalm");

    @Override
    protected String shader() {
        return DevelopScript.VERTEX + Shaders.PRECISION +
            "varying vec2 vUV;\n" +
            "uniform float uOffset;\n" + //where these layers begin in the picture
            DevelopScript.LIGHT + Shaders.TONE + Shaders.PAST + Shaders.MOOD +
            "uniform float uCalm;\n" +
            "vec4 near(vec2 at) { return texture2D(uLayers, (max(at, .5) + vec2(0, uOffset)) * uPixel.xy); }\n" +
            "void main() {\n" +
            "  vec2 at = floor(vUV) + .5;\n" +
            "  vec4 g = texture2D(uLayers, (at + vec2(0, uOffset)) * uPixel.xy);\n" +
            "  if (g.a < .01) { gl_FragColor = vec4(0); return; }\n" +
            "  float l = dot(g.rgb / g.a, vec3(.3, .55, .15)), now = texture2D(uLight, at * uPixel.zw).a;\n" +
            "  if (uCalm > .5) {\n" +
            "    vec4 a = near(at + vec2(-3, -1)) + near(at + vec2(1, -3)) + near(at + vec2(3, 1)) + near(at + vec2(-1, 3)) + g;\n" +
            "    l = dot(a.rgb, vec3(.3, .55, .15)) / a.a;\n" +
            "  }\n" +
            "  gl_FragColor = vec4(past(tone(paint(g.rgb / g.a, l, lightAt(at), now)), now), g.a);\n" +
            "}\n";
    }
}
