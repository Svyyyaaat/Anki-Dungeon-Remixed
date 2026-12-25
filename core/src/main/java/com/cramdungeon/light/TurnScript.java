package com.cramdungeon.light;

import com.watabou.noosa.NoosaScript;

/** Puts one picture on another as it is, for {@link Turning}. */
public class TurnScript extends NoosaScript {

    @Override
    protected String shader() {
        return DevelopScript.VERTEX + Shaders.PRECISION +
            "varying vec2 vUV;\n" +
            "uniform sampler2D uTex;\n" +
            "void main() { gl_FragColor = texture2D(uTex, vUV); }\n";
    }
}
