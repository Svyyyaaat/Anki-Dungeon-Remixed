package com.cramdungeon.light;

import com.watabou.glwrap.Uniform;
import com.watabou.noosa.NoosaScript;

/** Covers the whole screen with a picture of it, or with black. */
public class CurtainScript extends NoosaScript {

    final Uniform uCover = uniform("uCover");

    @Override
    protected String shader() {
        return
            "attribute vec4 aXYZW;\n" +
            "attribute vec2 aUV;\n" +
            "varying vec2 vUV;\n" +
            "void main() { gl_Position = vec4(aXYZW.xy, 0, 1); vUV = aUV; }\n" +
            "//\n" +
            Shaders.PRECISION +
            "varying vec2 vUV;\n" +
            "uniform sampler2D uTex;\n" +
            "uniform vec2 uCover;\n" + //with the picture or without, and how much of it
            "void main() { gl_FragColor = vec4(texture2D(uTex, vUV).rgb * uCover.x, uCover.y); }\n";
    }
}
