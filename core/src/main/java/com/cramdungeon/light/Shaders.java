package com.cramdungeon.light;

/** What several of the programs for the graphics chip have in common. */
final class Shaders {

    //positions on the map need more precision than colors do
    static final String PRECISION =
            "#ifdef GL_ES\n" +
            "  #ifdef GL_FRAGMENT_PRECISION_HIGH\n" +
            "    precision highp float;\n" +
            "  #else\n" +
            "    precision mediump float;\n" +
            "  #endif\n" +
            "#endif\n";

    /** Many fires together don't get brighter than this: small lights stay as they are, big ones only come close to it. */
    static final String CAPPED =
            "vec3 capped(vec3 c, float most) {\n" +
            "  float m = max(max(c.r, c.g), c.b) / most;\n" +
            //the fourth root of 1 + m^4, without numbers that are too big for simple phones
            "  float big = max(m, 1.), small = min(m, 1.) / big;\n" +
            "  small *= small;\n" +
            "  return c / (big * sqrt(sqrt(1. + small * small)));\n" +
            "}\n";

    /** Colors of what the hero only remembers: a little colder, whatever burns there. */
    static final String PAST =
            "uniform vec3 uPast;\n" +
            "vec3 past(vec3 c, float now) {\n" +
            "  float l = dot(c, vec3(.3, .55, .15));\n" +
            "  return mix(mix(vec3(l), c, .95) * uPast, c, now);\n" +
            "}\n";

    /** Bright light doesn't just turn white, and dark places are a little colder than bright ones. */
    static final String TONE =
            "uniform vec3 uShade;\n" +
            "uniform vec3 uBright;\n" +
            "uniform vec3 uMood;\n" +
            "vec3 tone(vec3 c) {\n" +
            "  c *= 1.95;\n" +
            "  c = c * (1. + c * .12) / (1. + c * .62);\n" +
            "  float l = dot(c, vec3(.3, .55, .15));\n" +
            "  c = mix(vec3(l), c, 1.16) * mix(uShade, uBright, smoothstep(0., .55, l));\n" +
            "  return pow(max(c, 0.), vec3(.88));\n" +
            "}\n" +
            //one color for all shadows of a place; it is as bright as white
            "vec3 mood(vec3 c, float some) { return mix(c, dot(c, vec3(.3, .55, .15)) * uMood, some); }\n" +
            //how things look in light and in shadow: where it is dark, their pattern is fainter, they have less color of
            //their own and more of the shadows', and light brings it all out; see also TileScript
            "vec3 paint(vec3 own, vec3 light) {\n" +
            "  float lit = smoothstep(.16, .85, dot(light, vec3(.3, .55, .15)));\n" +
            "  float l = dot(own, vec3(.3, .55, .15));\n" +
            "  float want = mix(.29 + (l - .29) * .42, .18 + (l - .18) * 1.14, lit);\n" +
            "  vec3 g = mix(vec3(l), own, mix(.72, 1., lit)) * max(want, 0.) / max(l, .03) * smoothstep(.0, .05, l);\n" +
            "  return g * mood(light, mix(.45, .10, lit)) * (.46 + .66 * lit);\n" +
            "}\n";
}
