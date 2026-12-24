package com.cramdungeon.light;

import com.watabou.glwrap.Uniform;
import com.watabou.noosa.NoosaScript;

/** Makes a picture smaller, or spreads it to one side. Both together turn whatever shines into soft light. */
public class SpreadScript extends NoosaScript {

    final Uniform uStep = uniform("uStep"), uMode = uniform("uMode"), uBefore = uniform("uBefore"), uShift = uniform("uShift"), uLeft = uniform("uLeft");

    @Override
    protected String shader() {
        return DevelopScript.VERTEX + LitScript.PRECISION +
            "varying vec2 vUV;\n" +
            "uniform sampler2D uTex;\n" +
            "uniform vec2 uStep;\n" +
            "uniform float uMode;\n" +
            "uniform sampler2D uBefore;\n" + //the last picture, which goes over into this one
            "uniform vec4 uShift;\n" +       //where to look in it
            "uniform float uLeft;\n" +       //and how much is left of it
            "vec3 at(float x, float y) { return texture2D(uTex, vUV + uStep * vec2(x, y)).rgb; }\n" +
            "vec3 root(float x) { vec3 c = texture2D(uTex, vUV + uStep * x).rgb; return c * c; }\n" +
            "void main() {\n" +
            "  vec3 c;\n" +
            "  if (uMode < .5) c = (at(-1., -1.) + at(1., -1.) + at(-1., 1.) + at(1., 1.)) * .25;\n" +
            "  else c = root(0.) * .20 + (root(-1.5) + root(1.5)) * .17 + (root(-3.5) + root(3.5)) * .12 + (root(-5.5) + root(5.5)) * .07 + (root(-7.5) + root(7.5)) * .04;\n" +
            "  if (uMode > 1.5) { vec3 before = texture2D(uBefore, (gl_FragCoord.xy + uShift.xy) * uShift.zw).rgb; c = mix(c, before * before, uLeft); }\n" +
            //the square root, as there are so few steps for dark colors
            "  gl_FragColor = vec4(sqrt(c), 1.);\n" +
            "}\n";
    }
}
