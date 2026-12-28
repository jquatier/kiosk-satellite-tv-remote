// SPDX-License-Identifier: Apache-2.0
package io.github.jquatier.tvremote;

/** Checks the colors a template hands the renderer. */
public final class ColorsTest {
    public static void main(String[] args) {
        assert Colors.parse("#22d3ee") == 0xff22d3ee;
        assert Colors.parse(" #FFF ") == 0xffffffff;
        assert Colors.parse("#11223380") == 0x80112233;
        assert Colors.parse("rgb(255, 0, 16)") == 0xffff0010;
        assert Colors.parse("rgba(34, 211, 238, .5)") == 0x8022d3ee;
        assert Colors.parse("rgb(100% 0% 0% / 50%)") == 0x80ff0000;
        assert Colors.parse("amber") == 0xffffc107;
        assert Colors.parse("deep_purple") == 0xff6e41ab;
        assert Colors.parse("light-gray") == 0xffbdbdbd;
        assert Colors.parse(0x112233) == 0xff112233;
        assert Colors.parse(0x80112233L) == 0x80112233;
        assert Colors.parse(-1) == 0xffffffff;
        assert Colors.parse("skin.text") == null;
        assert Colors.parse("#12") == null;
        assert Colors.parse("#zzzzzz") == null;
        assert Colors.parse("rgb(1,2)") == null;
        assert Colors.parse(null) == null;
        assert Colors.parse(true, 7) == 7;
        assert Colors.withAlpha(0xff102030, 0.5f) == 0x80102030;
        assert Colors.mix(0xff000000, 0xffffffff, 0f) == 0xff000000;
        assert Colors.mix(0xff000000, 0xffffffff, 1f) == 0xffffffff;
        assert Colors.mix(0xff000000, 0xff00ff00, 0.5f) == 0xff008000;
        System.out.println("ColorsTest passed");
    }
}
