package com.cramdungeon.light;

import com.watabou.glwrap.Uniform;
import com.watabou.noosa.NoosaScript;

/** The soft light around everything that shines, added to the finished picture. */
public class BloomScript extends NoosaScript {

    final Uniform uStrength = uniform("uStrength");

    @Override
    protected String shader() {
        return
            "uniform mat4 uCamera;\n" +
            "attribute vec4 aXYZW;\n" +
            "attribute vec2 aUV;\n" +
            "varying vec2 vUV;\n" +
            "void main() { gl_Position = uCamera * vec4(aXYZW.xy, 0, 1); vUV = aUV; }\n" +
            "//\n" +
            LitScript.PRECISION +
            "varying vec2 vUV;\n" +
            "uniform sampler2D uTex;\n" +
            "uniform float uStrength;\n" +
            "void main() {\n" +
            "  vec3 c = texture2D(uTex, vUV).rgb;\n" +
            "  gl_FragColor = vec4(c * c * uStrength, 1.);\n" +
            "}\n";
    }
}
