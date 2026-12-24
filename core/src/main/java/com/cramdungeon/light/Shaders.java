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
