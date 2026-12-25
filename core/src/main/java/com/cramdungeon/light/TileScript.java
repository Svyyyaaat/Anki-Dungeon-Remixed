package com.cramdungeon.light;

import com.watabou.glwrap.Uniform;
import com.watabou.noosa.NoosaScript;

/**
 * Draws tiles with less color of their own, so that everything in a room takes the color of the light.
 * What matters keeps its color: doors, and in a mine what can be mined.
 */
public class TileScript extends CanvasScript {

    private final Uniform uOwn = uniform("uOwn"), uHot = uniform("uHot"), uSheet = uniform("uSheet");
    private static RegionLight region;

    static void region(RegionLight now) {
        region = now;
    }

    @Override
    protected void prepare() {
        own(uOwn, uHot);
    }

    static void own(Uniform uOwn, Uniform uHot) {
        uOwn.value1f(region.own);
        uHot.value1f(region.cracks ? 1 : 0);
    }

    /** Whether what comes next is from the sheet with all the usual tiles. */
    static void sheet(boolean usual) {
        NoosaScript script = NoosaScript.get();
        if (script instanceof TileScript) ((TileScript) script).uSheet.value1f(usual ? 1 : 0);
    }

    static final String OWN =
            "uniform float uOwn, uHot;\n" +
            "vec3 own(vec3 c, float some) {\n" +
            //cracks in the ground and candles, see DevelopScript
            "  if (uHot > .5 && c.r > .3 && (c.g < c.r * .2 || c.r > .9 && c.g > .85)) some = 1.;\n" +
            "  return mix(vec3(dot(c, vec3(.3, .55, .15))), c, some);\n" +
            "}\n" +
            //how much the doors in the usual sheet keep, the plain ones as well as those with a lock or of crystal
            "float doors(vec2 uv) {\n" +
            "  vec2 at = uv * 16., tile = floor(at);\n" +
            "  return tile.y == 7. && tile.x < 4. || tile.y == 13. && at.y < 13.35 || tile.y == 14. && tile.x < 6. ? .85 : 0.;\n" +
            "}\n";

    @Override
    protected String shader() {
        return VERTEX + Shaders.PRECISION +
            "varying vec2 vUV;\n" +
            "uniform sampler2D uTex;\n" +
            "uniform vec4 uColorM;\n" +
            "uniform vec4 uColorA;\n" +
            "uniform float uSheet;\n" +
            OWN +
            "void main() {\n" +
            "  vec4 c = texture2D(uTex, vUV) * uColorM + uColorA;\n" +
            "  gl_FragColor = vec4(own(c.rgb, max(uOwn, uSheet * doors(vUV))), c.a);\n" +
            "}\n";
    }
}
