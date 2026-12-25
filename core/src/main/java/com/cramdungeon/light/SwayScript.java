package com.cramdungeon.light;

import com.badlogic.gdx.Gdx;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.watabou.glwrap.Uniform;

/**
 * Like {@link CanvasScript}, but plants move in the air: each row of a plant goes to the side by whole
 * pixels, the higher up the more. They also lean away from those who walk by, see {@link Breeze}. {@link #sheet} says which tiles of a picture are plants.
 */
public class SwayScript extends CanvasScript {

    /** How bright the top of a wall is, so that it doesn't draw more attention than the floor. */
    private static final float TOPS = .55f;

    static final int NONE = 0, FEATURES = 1, RAISED = 2, WALLS = 3;

    private final Uniform uTime = uniform("uTime"), uKind = uniform("uKind"), uTiles = uniform("uTiles"),
            uFeet = uniform("uFeet[0]"), uAny = uniform("uAny"), uClumps = uniform("uClumps");
    private static float time;
    private static Breeze breeze;

    static void time(float now, Breeze by) {
        time = now;
        breeze = by;
    }

    @Override
    protected void prepare() {
        uTime.value1f(time);
        boolean any = breeze != null && breeze.any();
        uAny.value1f(any ? 1 : 0);
        if (any) Gdx.gl.glUniform4fv(uFeet.location(), Breeze.MOST, breeze.places, 0);
    }

    /** Which picture comes next, and how many tiles are in a row of it. */
    void sheet(int kind) {
        uKind.value1f(kind);
        int area = Math.min((Dungeon.depth - 1) / 5, 4);
        uClumps.value1f(area == 2 || area == 4 ? 1 : 0);
        uTiles.value1f(kind == RAISED ? 8 : 16);
    }

    @Override
    protected String shader() {
        return VERTEX + Shaders.PRECISION +
            "varying vec2 vUV;\n" +
            "varying vec2 vMap;\n" +
            "uniform sampler2D uTex;\n" +
            "uniform vec4 uColorM;\n" +
            "uniform vec4 uColorA;\n" +
            "uniform float uTime, uKind, uTiles, uAny, uClumps;\n" +
            "uniform vec4 uFeet[" + Breeze.MOST + "];\n" +
            "void main() {\n" +
            "  vec2 uv = vUV;\n" +
            "  vec2 tile = floor(uv * uTiles);\n" +
            "  float plant = 0., above = 0., light = 1., clumps = 0.;\n" +
            "  if (uKind < 1.5) {\n" + //plants, high grass, trampled grass, short grass
            "    if (tile.y == 7.) plant = tile.x == 0. || tile.x == 4. || tile.x == 12. ? 0. : .7;\n" +
            "    else if (tile.y > 7. && tile.y < 13. && tile.x < 6.) plant = tile.x < 2. ? 1. : tile.x < 4. ? .5 : .0;\n" +
            "    if (tile.y > 7.) clumps = uClumps;\n" +
            "  } else if (uKind < 2.5) {\n" +
            "    if (tile.x < 4.) plant = mod(tile.x, 2.) < .5 ? 1. : .5;\n" +
            "    clumps = uClumps;\n" +
            "  } else if (tile.y == 14. && (tile.x == 10. || tile.x == 11. || tile.x == 13. || tile.x == 14.)) {\n" +
            "    plant = tile.x == 10. || tile.x == 13. ? 1. : .5; above = 1.; clumps = uClumps;\n" +
            "  } else {\n" + //the tops of the walls, also next to doors
            "    vec2 at = (uv * uTiles - tile) * 16.;\n" +
            "    if (tile.y > 8.5 && tile.y < 12.5 || tile.y == 13. && at.y > 5. || tile.y == 14. && tile.x < 2.5 && abs(at.x - 8.) > 5.) light = " + TOPS + ";\n" +
            "  }\n" +
            "  if (plant > 0.) {\n" +
            "    vec2 on = floor(vMap / 16.);\n" +
            "    on.y += above;\n" +
            "    float high = 1. - fract(uv.y * uTiles) + above;\n" +
            "    float row = floor(high * 5.) / 5.;\n" +
            "    float wind = sin(uTime * 1.1 + on.x * .9 + on.y * .35 + row * .8) * .7 + sin(uTime * 2.3 + on.x * 2.1 + on.y * 1.7) * .3;\n" +
            "    float to = wind * high * high * plant * (2.2 - clumps);\n" +
            "    if (uAny > .5) {\n" +
            //tufts of a few pixels stay together. The wide leaves of the caves and the mushrooms further down would be
            // torn to pieces by that, so all of it leans as one, and not as far
            "      vec2 tuft = vec2(clumps > .5 ? on.x * 16. + 8. : floor(vMap.x / 3.) * 3. + 1.5, on.y * 16. + 13.);\n" +
            "      float lean = 0.;\n" +
            "      for (int i = 0; i < " + Breeze.MOST + "; i++) {\n" +
            "        vec2 d = tuft - uFeet[i].xy;\n" +
            "        float near = max(0., 1. - length(d) / 25.);\n" +
            "        lean += near * (uFeet[i].z * clamp(d.x / 5., -1., 1.) * 1.5 + uFeet[i].w * .8);\n" +
            "      }\n" +
            "      to += clamp(lean, -1., 1.) * high * (clumps > .5 ? 2.2 : 1. + 5. * plant);\n" +
            "    }\n" +
            "    uv.x -= floor(to + .5) / (uTiles * 16.);\n" +
            "    if (floor(uv.x * uTiles) != tile.x) discard;\n" +
            "    light = mix(1., .62 + high * (.62 - .3 * clumps), min(1., plant * 1.4));\n" +
            "  }\n" +
            "  vec4 c = texture2D(uTex, uv);\n" +
            "  gl_FragColor = vec4(c.rgb * light, c.a) * uColorM + uColorA;\n" +
            "}\n";
    }
}
