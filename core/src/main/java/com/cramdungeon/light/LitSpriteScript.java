package com.cramdungeon.light;

import com.watabou.gltextures.SmartTexture;
import com.watabou.glwrap.Uniform;
import com.watabou.noosa.NoosaScript;
import com.watabou.utils.RectF;

/**
 * Draws characters and items in the light at their feet. The two strongest lamps shine on the side that
 * faces them, with a bright line along the edge.
 */
public class LitSpriteScript extends NoosaScript {

    private final Uniform uShade = uniform("uShade"), uBright = uniform("uBright"), uSoft = uniform("uSoft"),
            uPixel = uniform("uPixel"), uFrame = uniform("uFrame"), uWay1 = uniform("uWay1"), uWay2 = uniform("uWay2"),
            uLamp1 = uniform("uLamp1"), uLamp2 = uniform("uLamp2"), uGlow = uniform("uGlow"), uGlowing = uniform("uGlowing"),
            uMood = uniform("uMood"), uOwn = uniform("uOwn");

    void region(RegionLight region, float[] mood) {
        uTex.value1i(0);
        uGlow.value1i(1);
        uShade.value3f(region.shade[0], region.shade[1], region.shade[2]);
        uBright.value3f(region.bright[0], region.bright[1], region.bright[2]);
        uMood.value3f(mood[0], mood[1], mood[2]);
    }

    /** How much color of its own it keeps where that is faint, and where it is strong, and how bright its upper edge is. */
    void own(float faint, float strong, float edge) {
        uOwn.value3f(faint, strong, edge);
    }

    /** Light from everywhere, and the two lamps: where they are (x, up, to the front) and their colors. */
    void light(float[] soft, float[] way1, float[] lamp1, float[] way2, float[] lamp2) {
        uSoft.value3f(soft[0], soft[1], soft[2]);
        uWay1.value3f(way1[0], way1[1], way1[2]);
        uLamp1.value3f(lamp1[0], lamp1[1], lamp1[2]);
        uWay2.value3f(way2[0], way2[1], way2[2]);
        uLamp2.value3f(lamp2[0], lamp2[1], lamp2[2]);
    }

    /** Fire and spells near: where to look in their picture, how strong they are, and how far to look to the sides. */
    void glow(float u, float v, float strength, float side) {
        uGlowing.value4f(u, v, strength, side);
    }

    @Override
    public void picture(SmartTexture texture, RectF frame, boolean flipped) {
        uPixel.value2f((flipped ? -1f : 1f) / texture.width, 1f / texture.height);
        uFrame.value4f(frame.left, frame.top, frame.right, frame.bottom);
    }

    @Override
    protected String shader() {
        return
            "uniform mat4 uCamera;\n" +
            "uniform mat4 uModel;\n" +
            "attribute vec4 aXYZW;\n" +
            "attribute vec2 aUV;\n" +
            "varying vec2 vUV;\n" +
            "void main() {\n" +
            "  gl_Position = uCamera * uModel * aXYZW;\n" +
            "  vUV = aUV;\n" +
            "}\n" +
            "//\n" +
            Shaders.PRECISION +
            "varying vec2 vUV;\n" +
            "uniform sampler2D uTex;\n" +
            "uniform vec4 uColorM;\n" +
            "uniform vec4 uColorA;\n" +
            "uniform vec4 uFrame;\n" +
            "uniform vec2 uPixel;\n" +
            "uniform sampler2D uGlow;\n" +
            "uniform vec4 uGlowing;\n" +
            "uniform vec3 uOwn;\n" +
            "uniform vec3 uSoft, uWay1, uWay2, uLamp1, uLamp2;\n" +
            Shaders.TONE +
            Shaders.MOOD +
            Shaders.CAPPED +
            //1 where the picture is empty
            "float gap(vec2 by) {\n" +
            "  vec2 p = vUV + by * uPixel;\n" +
            "  if (p.x < uFrame.x || p.y < uFrame.y || p.x > uFrame.z || p.y > uFrame.w) return 1.;\n" +
            "  return 1. - step(.5, texture2D(uTex, p).a);\n" +
            "}\n" +
            //light in a few steps, like someone would draw it
            "float steps(float x) { return x < .12 ? 0. : x < .45 ? .38 : x < .75 ? .72 : 1.; }\n" +
            "void main() {\n" +
            "  vec4 t = texture2D(uTex, vUV);\n" +
            "  vec4 c = t * uColorM;\n" +
            "  float l = gap(vec2(-1, 0)), r = gap(vec2(1, 0)), u = gap(vec2(0, -1)), d = gap(vec2(0, 1));\n" +
            "  vec2 side = vec2(r - l, u - d) * .55 + vec2(gap(vec2(3, 0)) - gap(vec2(-3, 0)), gap(vec2(0, -3)) - gap(vec2(0, 3))) * .35;\n" +
            "  float edge = max(max(l, r), max(u, d));\n" +
            "  vec3 facing = normalize(vec3(side * 1.25, .75));\n" +
            "  vec3 light = uSoft + uLamp1 * steps(dot(facing, uWay1)) + uLamp2 * steps(dot(facing, uWay2));\n" +
            "  if (uGlowing.z > 0.) {\n" +
            "    vec3 a = texture2D(uGlow, uGlowing.xy - vec2(uGlowing.w, 0)).rgb, b = texture2D(uGlow, uGlowing.xy + vec2(uGlowing.w, 0)).rgb;\n" +
            "    light += capped((a * a * steps(.35 - side.x) + b * b * steps(.35 + side.x)) * uGlowing.z * .8, .25);\n" +
            "  }\n" +
            //enough color to belong here, but white hair stays white
            "  light = mix(vec3(dot(light, vec3(.35, .5, .15))), light, .76);\n" +
            "  vec3 rim = (uLamp1 * smoothstep(.25, .6, dot(side, normalize(uWay1.xy + 1e-4)))\n" +
            "      + uLamp2 * smoothstep(.25, .6, dot(side, normalize(uWay2.xy + 1e-4)))) * edge;\n" +
            //light from above runs along the upper edge
            "  rim += (uSoft * .9 + (uLamp1 + uLamp2) * .25) * edge * max(side.y + .35, 0.) * uOwn.z;\n" +
            //the colors that make someone easy to tell stay, the rest belongs to the place
            "  float most = max(max(c.r, c.g), c.b), strong = smoothstep(.2, .65, (most - min(min(c.r, c.g), c.b)) / max(most, .01));\n" +
            "  c.rgb = mix(vec3(dot(c.rgb, vec3(.3, .55, .15))), c.rgb, mix(uOwn.x, uOwn.y, strong));\n" +
            "  float body = .68 + .25 * clamp(side.y, -1., 1.);\n" +
            "  vec3 o = c.rgb * mood(light, .22) * body + mood(rim, .1) * (c.rgb * 1.6 + mix(.24, .08, strong) * uColorM.rgb);\n" +
            "  o /= 1. + max(max(o.r, o.g), o.b) * .42;\n" +
            "  gl_FragColor = vec4(tone(o), c.a) + uColorA;\n" +
            "}\n";
    }
}
