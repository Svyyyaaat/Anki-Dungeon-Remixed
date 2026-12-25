package com.cramdungeon.light;

import com.watabou.glwrap.Uniform;
import com.watabou.noosa.NoosaScript;

/** Mixes the light for the part of the map that is on the screen, one point for each pixel of the tiles. */
public class ComposeScript extends NoosaScript {

    final Uniform uBaked = uniform("uBaked"), uKinds = uniform("uKinds"), uSeen = uniform("uSeen"), uMask = uniform("uMask"),
            uOrigin = uniform("uOrigin"), uSize = uniform("uSize"), uView = uniform("uView"), uHero = uniform("uHero"),
            uSky = uniform("uSky"), uFill = uniform("uFill"), uTorchA = uniform("uTorchA"), uTorchB = uniform("uTorchB"),
            uAbove = uniform("uAbove"), uLamp = uniform("uLamp"), uLeast = uniform("uLeast"),
            uFog = uniform("uFog"), uPast = uniform("uPast"), uFogSize = uniform("uFogSize"),
            uSwing = uniform("uSwing"), uGlow = uniform("uGlow"), uGlowing = uniform("uGlowing"),
            uGustA = uniform("uGustA"), uGustB = uniform("uGustB"), uBoss = uniform("uBoss"), uBossAt = uniform("uBossAt");

    /** Where a point of the picture is in the world, and which way the surface there faces. */
    static final String PLACE =
            "uniform sampler2D uKinds;\n" +
            "uniform vec2 uOrigin;\n" +
            "uniform vec2 uSize;\n" +
            "vec3 P, N;\n" +
            "bool edge;\n" +
            "vec2 pixel;\n" +
            "void place() {\n" +
            "  pixel = floor(gl_FragCoord.xy) + uOrigin + .5;\n" +
            "  vec2 tile = floor(pixel / 16.);\n" +
            "  float kind = texture2D(uKinds, (tile + .5) / uSize).r;\n" +
            "  P = vec3(pixel.x / 16., 0., pixel.y / 16.); N = vec3(0, 1, 0);\n" +
            "  float down = pixel.y - tile.y * 16.;\n" +
            "  edge = kind > .75 ? false : kind > .25 && down < 4.;\n" +
            "  if (kind > .25 && kind < .75) { P = vec3(P.x, (16. - down) / 12. * 1.12, tile.y + 1.03); N = vec3(0, 0, 1); }\n" +
            "  else if (kind > .75) edge = true;\n" +
            "}\n";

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
            "uniform sampler2D uBaked, uSeen, uMask, uGlow, uFog;\n" +
            "uniform float uPast;\n" + //1 / how dark the fog is in places the hero only remembers
            "uniform vec2 uFogSize;\n" +
            "uniform vec3 uGlowing;\n" + //how much light comes from what shines, and 1 / size of that picture
            "uniform vec3 uSky, uFill, uTorchA, uTorchB, uAbove, uLamp;\n" +
            "uniform vec4 uLeast;\n" +
            "uniform vec2 uSwing;\n" + //lamps that hang there move: when, and how far
            "uniform vec4 uHero;\n" + //x, up, z, how far the lamp shines
            "uniform vec3 uGustA, uGustB;\n" + //x, z of a torch that someone just ran past, and how much light that takes
            "uniform vec3 uBoss, uBossAt;\n" + //the light of a boss, where it is, and how far that has come
            PLACE +
            Shaders.CAPPED +
            "void main() {\n" +
            "  place();\n" +
            "  vec4 b = texture2D(uBaked, pixel / (uSize * 16.));\n" +
            "  if (uSwing.y > 0.) b.b = texture2D(uBaked, (pixel - vec2(floor(sin(uSwing.x + texture2D(uKinds, (floor(pixel / 16.) + .5) / uSize).b * 6.2832) * uSwing.y + .5), 0.)) / (uSize * 16.)).b;\n" +
            "  b *= b;\n" +
            "  vec4 m = texture2D(uMask, vUV);\n" +
            "  float blocked = max(m.r, m.g);\n" +
            "  if (uGustA.z > 0.) b.rg *= 1. - uGustA.z * smoothstep(5., 1., distance(P.xz, uGustA.xy));\n" +
            "  if (uGustB.z > 0.) b.rg *= 1. - uGustB.z * smoothstep(5., 1., distance(P.xz, uGustB.xy));\n" +
            "  vec3 light = uSky * b.a * (1. - blocked * .3) + uTorchA * b.r * (1. - m.r) + uTorchB * b.g * (1. - m.g) + uAbove * b.b * (1. - m.b * .9);\n" +
            "  if (uBossAt.z > 0.) {\n" +
            "    float off = distance(P.xz, uBossAt.xy);\n" +
            "    light += uBoss * (.3 + .7 * b.a) * step(.004, b.a) * (1. - blocked * .3) * smoothstep(0., 3.5, uBossAt.z - off) * (.5 + .5 * smoothstep(9., 0., off));\n" +
            "  }\n" +
            //the hero's lamp, only where they can see
            "  vec3 way = uHero.xyz - P;\n" +
            "  float far = length(way);\n" +
            "  float lamp = clamp(1. - far / uHero.w, 0., 1.);\n" +
            "  lamp *= lamp * (3. - 2. * lamp) * max((dot(N, way) / far + .35) / 1.35, 0.) * step(-.02, dot(N, way));\n" +
            "  lamp *= smoothstep(.5, .9, texture2D(uSeen, (P.xz - vec2(0., N.z * .5)) / uSize).r);\n" +
            "  if (edge) lamp = 0.;\n" +
            "  light += uLamp * lamp * (1. - max(blocked, m.b) * .5) + uFill * step(.004, b.a);\n" +
            //nothing is darker than this, but what is bright doesn't get any brighter
            "  float least = uLeast.a * (.6 + .4 * b.a) * step(.004, b.a);\n" +
            "  float here = dot(light, vec3(.3, .55, .15));\n" +
            "  light += uLeast.rgb * (sqrt(sqrt(here * here * here * here + least * least * least * least)) - here);\n" +
            "  light *= 1. - m.a;\n" +
            //fire and spells, further away than their own shine
            "  if (uGlowing.x > 0. && b.a > .004) {\n" +
            "    vec2 at = (floor(gl_FragCoord.xy) + .5) * uGlowing.yz;\n" +
            "    vec3 shine = texture2D(uGlow, at).rgb;\n" +
            "    shine *= shine * uGlowing.x;\n" +
            "    light += capped(shine, .8) * (1. - m.a);\n" +
            "  }\n" +
            //what isn't in sight is as the hero remembers it: no fire burns there, all is in the same quiet light
            "  float now = clamp(1. - texture2D(uFog, pixel * uFogSize).a * uPast, 0., 1.);\n" +
            "  float was = dot(light, vec3(.3, .55, .15));\n" +
            "  light = mix(vec3(step(.004, b.a)) * (.85 + .95 * was / (1. + was * .4)), light, now);\n" +
            //soft steps, so it looks painted
            "  float l = max(max(light.r, light.g), light.b) + .0001;\n" +
            "  float s = sqrt(l) * 9.;\n" +
            "  float q = (floor(s) + smoothstep(.35, .65, fract(s))) / 9.;\n" +
            "  light *= mix(1., q * q / l, .75);\n" +
            "  gl_FragColor = vec4(sqrt(light * .25), now);\n" +
            "}\n";
    }
}
