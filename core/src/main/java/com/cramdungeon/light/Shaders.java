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

    /**
     * One color for all shadows of a place, and how things look in light and in shadow: where it is dark, their
     * pattern is faint and everything has the color of the shadows, and only light brings it out. What is very
     * different from the ground around it or has a strong color, such as a trap, can be seen just as well in the dark.
     */
    static final String MOOD =
            "uniform vec3 uMood;\n" + //as bright as white
            "vec3 mood(vec3 c, float some) { return mix(c, dot(c, vec3(.3, .55, .15)) * uMood, some); }\n" +
            "float lit(vec3 light) { return smoothstep(.45, 1.5, dot(light, vec3(.3, .55, .15))); }\n" +
            //what a thing looks like, how bright it is around there, and the light, if someone sees it now
            "vec3 paint(vec3 own, float around, vec3 light, float now) {\n" +
            "  float lit = lit(light), l = dot(own, vec3(.3, .55, .15));\n" +
            "  float most = max(max(own.r, own.g), own.b), strong = smoothstep(.3, .6, (most - min(min(own.r, own.g), own.b)) / max(most, .1));\n" +
            "  float want = around + (l - around) * mix(.45, 1.08, max(lit * now, max(strong, smoothstep(.10, .26, abs(l - around)))));\n" +
            "  return own * want / max(l, .02) * mood(light, mix(.55, .08, lit) * (1. - .7 * strong)) * (.94 + .15 * lit);\n" +
            "}\n";

    /** Bright light doesn't just turn white, and dark places are a little colder than bright ones. */
    static final String TONE =
            "uniform vec3 uShade;\n" +
            "uniform vec3 uBright;\n" +
            "vec3 tone(vec3 c) {\n" +
            "  c *= 1.95;\n" +
            "  c = c * (1. + c * .12) / (1. + c * .62);\n" +
            "  float l = dot(c, vec3(.3, .55, .15));\n" +
            "  c = mix(vec3(l), c, 1.16) * mix(uShade, uBright, smoothstep(0., .55, l));\n" +
            "  return pow(max(c, 0.), vec3(.88));\n" +
            "}\n";
}
