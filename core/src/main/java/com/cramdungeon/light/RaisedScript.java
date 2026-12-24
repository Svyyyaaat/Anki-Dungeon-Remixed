package com.cramdungeon.light;

import com.watabou.glwrap.Uniform;
import com.watabou.noosa.NoosaScript;

/** Puts the light on what is drawn above the characters: walls, and the tips of high grass. */
public class RaisedScript extends NoosaScript {

    final Uniform uLayers = uniform("uLayers"), uLight = uniform("uLight"), uPixel = uniform("uPixel"), uOffset = uniform("uOffset"),
            uShade = uniform("uShade"), uBright = uniform("uBright");

    @Override
    protected String shader() {
        return DevelopScript.VERTEX + LitScript.PRECISION +
            "varying vec2 vUV;\n" +
            "uniform float uOffset;\n" + //where these layers begin in the picture
            DevelopScript.LIGHT + LitScript.TONE +
            "void main() {\n" +
            "  vec2 at = floor(vUV) + .5;\n" +
            "  vec4 g = texture2D(uLayers, (at + vec2(0, uOffset)) * uPixel.xy);\n" +
            "  if (g.a < .01) { gl_FragColor = vec4(0); return; }\n" +
            "  gl_FragColor = vec4(tone(g.rgb / g.a * lightAt(at)), g.a);\n" +
            "}\n";
    }
}
