package com.cramdungeon.light;

import com.watabou.glwrap.Uniform;
import com.watabou.noosa.NoosaScript;

/**
 * Puts the light on the ground that was drawn before: tiles are simply lit, and where nothing covers the
 * water, it gets waves, shows what stands behind it, and glitters.
 */
public class DevelopScript extends NoosaScript {

    final Uniform uLayers = uniform("uLayers"), uLight = uniform("uLight"), uKinds = uniform("uKinds"), uNoise = uniform("uNoise"),
            uView = uniform("uView"), uPixel = uniform("uPixel"), uSize = uniform("uSize"), uTime = uniform("uTime"),
            uShade = uniform("uShade"), uBright = uniform("uBright"), uWater = uniform("uWater"), uDeep = uniform("uDeep"),
            uHaze = uniform("uHaze"), uGlow = uniform("uGlow");

    /** Light at a point of the picture. */
    static final String LIGHT =
            "uniform sampler2D uLayers, uLight;\n" +
            "uniform vec4 uPixel;\n" + //1 / size of the layers and of the light
            "vec3 lightAt(vec2 at) {\n" +
            "  vec3 light = texture2D(uLight, at * uPixel.zw).rgb;\n" +
            "  return light * light * 4.;\n" +
            "}\n";

    static final String VERTEX =
            "attribute vec4 aXYZW;\n" +
            "attribute vec2 aUV;\n" +
            "varying vec2 vUV;\n" +
            "void main() { gl_Position = vec4(aXYZW.xy, 0, 1); vUV = aUV; }\n" +
            "//\n";

    @Override
    protected String shader() {
        return VERTEX + LitScript.PRECISION +
            "varying vec2 vUV;\n" + //in pixels of the picture
            "uniform sampler2D uKinds, uNoise;\n" +
            "uniform vec4 uView;\n" + //where the picture begins on the map
            "uniform vec2 uSize;\n" +
            "uniform float uTime;\n" +
            "uniform vec3 uWater, uDeep, uHaze;\n" +
            "uniform vec4 uGlow;\n" +
            LIGHT + LitScript.TONE +
            "float land(vec2 at) { return step(.5, texture2D(uLayers, at * uPixel.xy).a); }\n" +
            "vec3 water(vec2 at, vec2 q, vec3 own) {\n" +
            "  vec3 light = lightAt(at);\n" +
            "  float a = texture2D(uNoise, vec2(q.x * .35 + uTime * 1.1, q.y * .9 - uTime * 1.6) / 64.).r;\n" +
            "  float b = texture2D(uNoise, vec2(q.x * .8 - uTime * .9, q.y * 1.7 + uTime * .5) / 64. + .37).g;\n" +
            "  float wave = a * .6 + b * .4;\n" +
            "  light /= 1. + max(max(light.r, light.g), light.b) * .35;\n" + //water never gets as bright as stone
            "  vec3 c = own * uWater * (light * .9 + .03);\n" +
            //the wall behind it, upside down
            "  vec2 tile = floor(q / 16.);\n" +
            "  float row = q.y - tile.y * 16.;\n" +
            "  float behind = texture2D(uKinds, (tile + vec2(.5, -.5)) / uSize).r;\n" +
            "  vec3 back = uDeep;\n" +
            "  if (behind > .25 && behind < .75) {\n" +
            "    vec2 from = vec2(at.x + floor((wave - .5) * (2. + row * .5) + .5), at.y - 2. * row - 1.);\n" +
            "    back = mix(texture2D(uLayers, from * uPixel.xy).rgb * lightAt(from), uDeep, smoothstep(4., 16., row));\n" +
            "  }\n" +
            "  c += back * (.5 + .5 * (wave - .5));\n" +
            //the floor is a little higher than the water
            "  float above = land(at - vec2(0, 1)) * .55 + land(at - vec2(0, 2)) * .3;\n" +
            "  c *= 1. - above * (behind > .25 && row < 2. ? .3 : 1.);\n" +
            //a thin line of light along the shore, that comes and goes
            "  float near = 1.5 + floor(a * 3.);\n" +
            "  float shore = max(max(land(at + vec2(near, 0)), land(at - vec2(near, 0))), land(at + vec2(0, near)));\n" +
            "  float touch = max(max(land(at + vec2(1, 0)), land(at - vec2(1, 0))), land(at + vec2(0, 1)));\n" +
            "  c += light * shore * (1. - touch) * step(.5, b) * .10;\n" +
            "  float spark = step(.68, wave) * step(.72, texture2D(uNoise, (floor(q * vec2(.5, 1.)) + .5 + floor(uTime) * 7.) / 64.).b);\n" +
            "  c += light * spark * .32;\n" +
            "  return c * (.88 + .3 * wave) + own * uGlow.rgb * (.5 + wave);\n" +
            "}\n" +
            "void main() {\n" +
            "  vec2 at = floor(vUV) + .5;\n" +
            "  vec2 q = floor(at + uView.xy);\n" +
            "  vec4 g = texture2D(uLayers, at * uPixel.xy);\n" +
            "  vec3 c;\n" +
            "  if (g.a > .5) {\n" +
            "    c = g.rgb * lightAt(at);\n" +
            "    if (uGlow.a > 0. && texture2D(uKinds, (floor(q / 16.) + .5) / uSize).g > .9) {\n" + //mist deep down
            "      float n = texture2D(uNoise, vec2(q.x * .17 + uTime * .2, q.y * .34 + uTime * .1) / 64.).r * .65 + texture2D(uNoise, vec2(q.x * .5 - uTime * .2, q.y * .9) / 64.).g * .35;\n" +
            "      n = floor(n * 8.) / 8.;\n" +
            "      float deep = 1. - smoothstep(.05, .22, max(max(g.r, g.g), g.b));\n" +
            "      c = mix(c, uHaze * (.25 + 2.4 * n * n), deep);\n" +
            "    }\n" +
            "  } else c = water(at, q, g.rgb);\n" +
            "  gl_FragColor = vec4(tone(c), 1.);\n" +
            "}\n";
    }
}
