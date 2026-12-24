package com.cramdungeon.light;

import com.watabou.glwrap.Uniform;

/**
 * Like {@link CanvasScript}, but plants move in the air: each row of a plant goes to the side by whole
 * pixels, the higher up the more. {@link #sheet} says which tiles of a picture are plants.
 */
public class SwayScript extends CanvasScript {

    static final int NONE = 0, FEATURES = 1, RAISED = 2, WALLS = 3;

    private final Uniform uTime = uniform("uTime"), uKind = uniform("uKind"), uTiles = uniform("uTiles");
    private static float time;

    static void time(float now) {
        time = now;
    }

    @Override
    protected void prepare() {
        uTime.value1f(time);
    }

    /** Which picture comes next, and how many tiles are in a row of it. */
    void sheet(int kind) {
        uKind.value1f(kind);
        uTiles.value1f(kind == RAISED ? 8 : 16);
    }

    @Override
    protected String shader() {
        return VERTEX + LitScript.PRECISION +
            "varying vec2 vUV;\n" +
            "varying vec2 vMap;\n" +
            "uniform sampler2D uTex;\n" +
            "uniform vec4 uColorM;\n" +
            "uniform vec4 uColorA;\n" +
            "uniform float uTime, uKind, uTiles;\n" +
            "void main() {\n" +
            "  vec2 uv = vUV;\n" +
            "  vec2 tile = floor(uv * uTiles);\n" +
            "  float plant = 0., above = 0., light = 1.;\n" +
            "  if (uKind < 1.5) {\n" + //plants, high grass, trampled grass, short grass
            "    if (tile.y == 7.) plant = tile.x == 0. || tile.x == 4. || tile.x == 12. ? 0. : .7;\n" +
            "    else if (tile.y > 7. && tile.y < 13. && tile.x < 6.) plant = tile.x < 2. ? 1. : tile.x < 4. ? .5 : .0;\n" +
            "  } else if (uKind < 2.5) {\n" +
            "    if (tile.x < 4.) plant = mod(tile.x, 2.) < .5 ? 1. : .5;\n" +
            "  } else if (tile.y == 14. && (tile.x == 10. || tile.x == 11. || tile.x == 13. || tile.x == 14.)) {\n" +
            "    plant = tile.x == 10. || tile.x == 13. ? 1. : .5; above = 1.;\n" +
            "  }\n" +
            "  if (plant > 0.) {\n" +
            "    vec2 on = floor(vMap / 16.);\n" +
            "    on.y += above;\n" +
            "    float high = 1. - fract(uv.y * uTiles) + above;\n" +
            "    float row = floor(high * 5.) / 5.;\n" +
            "    float wind = sin(uTime * 1.1 + on.x * .9 + on.y * .35 + row * .8) * .7 + sin(uTime * 2.3 + on.x * 2.1 + on.y * 1.7) * .3;\n" +
            "    uv.x -= floor(wind * high * high * plant * 2.2 + .5) / (uTiles * 16.);\n" +
            "    if (floor(uv.x * uTiles) != tile.x) discard;\n" +
            "    light = mix(1., .62 + high * .62, min(1., plant * 1.4));\n" +
            "  }\n" +
            "  vec4 c = texture2D(uTex, uv);\n" +
            "  gl_FragColor = vec4(c.rgb * light, c.a) * uColorM + uColorA;\n" +
            "}\n";
    }
}
