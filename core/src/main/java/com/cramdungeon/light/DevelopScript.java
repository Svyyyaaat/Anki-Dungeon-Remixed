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
            uHaze = uniform("uHaze"), uAlgae = uniform("uAlgae"), uPast = uniform("uPast"), uReal = uniform("uReal"), uWhat = uniform("uWhat"), uGold = uniform("uGold");

    /** Light at a point of the picture. */
    static final String LIGHT =
            "uniform sampler2D uLayers, uLight;\n" +
            "uniform vec4 uPixel;\n" + //1 / size of the layers and of the light
            "vec3 lightAt(vec2 at) {\n" +
            "  vec3 light = texture2D(uLight, at * uPixel.zw).rgb;\n" +
            "  return light * light * 4.;\n" +
            "}\n";

    /**
     * Bricks catch the light on the side that faces it, and what is lit gives some of its own color to what is next to it.
     * That comes from less than a tile away, so never through a wall, and only from what is in sight.
     */
    private static final String REAL =
            "uniform float uReal;\n" +
            "float gray(vec3 c) { return dot(c, vec3(.3, .55, .15)); }\n" +
            "vec3 ownAt(vec2 at) { vec4 g = texture2D(uLayers, at * uPixel.xy); return g.rgb * step(.5, g.a); }\n" +
            "vec3 shine(vec2 at) {\n" +
            "  vec4 light = texture2D(uLight, at * uPixel.zw);\n" +
            "  return ownAt(at) * light.rgb * light.rgb * 4. * light.a;\n" +
            "}\n" +
            "vec3 real(vec3 own, vec2 at, vec3 light, float now) {\n" +
            "  vec3 c = own * light;\n" +
            "  if (now * uReal < .01) return c;\n" +
            "  float bright = gray(light);\n" +
            "  vec2 to = vec2(gray(lightAt(at + vec2(3, 0))) - gray(lightAt(at - vec2(3, 0))), gray(lightAt(at + vec2(0, 3))) - gray(lightAt(at - vec2(0, 3))));\n" +
            "  vec2 up = vec2(gray(ownAt(at + vec2(1, 0))) - gray(ownAt(at - vec2(1, 0))), gray(ownAt(at + vec2(0, 1))) - gray(ownAt(at - vec2(0, 1))));\n" +
            "  float facing = clamp(-dot(up, to / (length(to) + .12)) * 2.2, -.45, .6);\n" +
            "  vec3 near = shine(at + vec2(9, 4)) + shine(at + vec2(-9, -4)) + shine(at + vec2(4, -9)) + shine(at + vec2(-4, 9));\n" +
            "  return c * (1. + facing * now * smoothstep(.3, 1.1, bright)) + (own * .8 + .06) * near * .21 * now * (1. - .85 * smoothstep(.9, 1.7, bright));\n" +
            "}\n";

    /** What gold in a wall adds to its own light: it shimmers slowly. Nothing else on such a tile has no blue at all. */
    static final String GOLD =
            "uniform float uGold;\n" +
            "vec3 gold(vec3 own, vec2 q, float now) {\n" +
            "  if (uGold * now < .01 || own.r < .3 || own.b > .02) return vec3(0);\n" +
            "  vec2 tile = floor(q / 16.) + .5;\n" +
            //the top of a wall is on the tile behind it
            "  if (max(texture2D(uKinds, tile / uSize).b, texture2D(uKinds, (tile + vec2(0, 1)) / uSize).b) < .5) return vec3(0);\n" +
            "  float n = texture2D(uNoise, vec2(q.x * .45 + uTime * .7, q.y * .45 - uTime * .3) / 64.).r;\n" +
            "  return own * vec3(1., .82, .6) * uGold * now * (.55 + .9 * n);\n" +
            "}\n";

    static final String VERTEX =
            "attribute vec4 aXYZW;\n" +
            "attribute vec2 aUV;\n" +
            "varying vec2 vUV;\n" +
            "void main() { gl_Position = vec4(aXYZW.xy, 0, 1); vUV = aUV; }\n" +
            "//\n";

    @Override
    protected String shader() {
        return VERTEX + Shaders.PRECISION +
            "varying vec2 vUV;\n" + //in pixels of the picture
            "uniform sampler2D uKinds, uNoise;\n" +
            "uniform vec4 uView;\n" + //where the picture begins on the map
            "uniform vec2 uSize;\n" +
            "uniform float uTime;\n" +
            "uniform vec3 uWater, uDeep, uHaze;\n" +
            "uniform vec3 uAlgae;\n" +
            "uniform vec4 uWhat;\n" + //whether there is mist, whether this is lava, and how strong cracks glow
            LIGHT + REAL + GOLD + Shaders.TONE + Shaders.PAST +
            "float land(vec2 at) { return step(.5, texture2D(uLayers, at * uPixel.xy).a); }\n" +
            "vec3 lava(vec2 at, vec2 q, vec3 own) {\n" +
            "  float a = texture2D(uNoise, vec2(q.x * .5 + uTime * .5, q.y * .8 - uTime * .35) / 64.).r;\n" +
            "  float b = texture2D(uNoise, vec2(q.x * 1.1 - uTime * .4, q.y * 1.5 + uTime * .25) / 64. + .37).g;\n" +
            "  float heat = own.g * 2.2 + a * .62 + b * .30;\n" +
            "  vec3 c = heat > .98 ? vec3(2.5, .95, .16) : heat > .80 ? vec3(1.55, .33, .035) : heat > .62 ? vec3(.80, .10, .018) : heat > .46 ? vec3(.36, .035, .012) : vec3(.13, .014, .012);\n" +
            "  float above = land(at - vec2(0, 1)) * .5 + land(at - vec2(0, 2)) * .25;\n" +
            "  return c * (1. - above) + own * lightAt(at) * .12;\n" +
            "}\n" +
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
            "  c += uAlgae * step(.962, texture2D(uNoise, (q + .5) / 64.).b) * smoothstep(.55, .75, a);\n" +
            "  return c * (.88 + .3 * wave);\n" +
            "}\n" +
            "void main() {\n" +
            "  vec2 at = floor(vUV) + .5;\n" +
            "  vec2 q = floor(at + uView.xy);\n" +
            "  vec4 g = texture2D(uLayers, at * uPixel.xy);\n" +
            "  vec3 c;\n" +
            "  if (g.a > .5) {\n" +
            "    float now = texture2D(uLight, at * uPixel.zw).a;\n" +
            "    c = real(g.rgb, at, lightAt(at), now) + gold(g.rgb, q, now);\n" +
            "    if (uWhat.z > 0. && g.g > .85 && g.r > .9) c = vec3(3.4, 2.1, .7) * (.6 + g.b);\n" + //the flame of a candle
            "    if (uWhat.z > 0. && g.r > .3 && g.g < g.r * .2) {\n" +
            "      float heat = texture2D(uNoise, (floor(q / 4.) * 1.3 + uTime * .55) / 64.).r;\n" +
            "      c = g.rgb * vec3(1.3, 1., 1.) + vec3(2.6, .62, .10) * g.r * g.r * uWhat.z * (.4 + 1.2 * heat);\n" +
            "    }\n" +
            "    if (uWhat.x > 0. && texture2D(uKinds, (floor(q / 16.) + .5) / uSize).g > .9) {\n" + //mist deep down
            "      float n = texture2D(uNoise, vec2(q.x * .17 + uTime * .2, q.y * .34 + uTime * .1) / 64.).r * .65 + texture2D(uNoise, vec2(q.x * .5 - uTime * .2, q.y * .9) / 64.).g * .35;\n" +
            "      n = floor(n * 8.) / 8.;\n" +
            "      float deep = 1. - smoothstep(.05, .22, max(max(g.r, g.g), g.b));\n" +
            "      c = mix(c, uHaze * (.25 + 2.4 * n * n), deep);\n" +
            "    }\n" +
            "  } else c = uWhat.y > 0. ? lava(at, q, g.rgb) : water(at, q, g.rgb);\n" +
            "  gl_FragColor = vec4(past(tone(c), texture2D(uLight, at * uPixel.zw).a), 1.);\n" +
            "}\n";
    }
}
