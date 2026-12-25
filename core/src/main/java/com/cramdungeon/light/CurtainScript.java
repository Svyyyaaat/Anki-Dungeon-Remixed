package com.cramdungeon.light;

import com.watabou.glwrap.Uniform;
import com.watabou.noosa.NoosaScript;

/** Everything gets dark but a circle, in steps as big as the pixels of the map. */
public class CurtainScript extends NoosaScript {

    final Uniform uSize = uniform("uSize"), uMiddle = uniform("uMiddle"), uCircle = uniform("uCircle"), uPicture = uniform("uPicture");

    @Override
    protected String shader() {
        return
            "uniform vec2 uSize;\n" + //of the screen, in pixels of the map
            "uniform vec2 uMiddle;\n" +
            "attribute vec4 aXYZW;\n" +
            "attribute vec2 aUV;\n" +
            "varying vec2 vUV;\n" +
            "varying vec2 vAt;\n" +
            "void main() { gl_Position = vec4(aXYZW.xy, 0, 1); vUV = aUV; vAt = aUV * uSize - uMiddle; }\n" +
            "//\n" +
            Shaders.PRECISION +
            "varying vec2 vUV;\n" +
            "varying vec2 vAt;\n" +
            "uniform sampler2D uTex;\n" +
            "uniform vec2 uCircle;\n" + //how big it is, and how wide each step
            "uniform float uPicture;\n" +
            "void main() {\n" +
            "  float far = length((floor(vAt) + .5) / 32.) * 32.;\n" +
            "  float dark = clamp(ceil((far - uCircle.x) / uCircle.y) * .25, 0., 1.);\n" +
            "  dark *= 2. - dark;\n" +
            "  gl_FragColor = uPicture > .5 ? vec4(texture2D(uTex, vUV).rgb * (1. - dark), 1.) : vec4(0., 0., 0., dark);\n" +
            "}\n";
    }
}
