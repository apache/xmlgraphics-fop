/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

/* $Id$ */

package org.apache.fop.svg.font;

import java.awt.geom.Point2D;
import java.text.StringCharacterIterator;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.apache.batik.gvt.font.GVTLineMetrics;

import org.apache.fop.fonts.Font;
import org.apache.fop.fonts.FontMetrics;

/**
 * Tests that SVG text draws Unicode spaces the font has no glyph for with the space glyph,
 * at the width FO text gives them, instead of the '#' missing-glyph character.
 */
public class UnicodeSpaceTestCase {

    private static final char NARROW_NBSP = ' ';

    private static final char THIN_SPACE = ' ';

    private static final int FONT_SIZE = 10000;

    @Test
    public void unicodeSpaceIsDisplayableWhenTheFontHasASpace() {
        Font font = mock(Font.class);
        when(font.hasChar(eq(' '))).thenReturn(true);
        when(font.hasChar(eq('1'))).thenReturn(true);
        FOPGVTFont gvtFont = new FOPGVTFont(font, null);
        assertTrue(gvtFont.canDisplay(NARROW_NBSP));
        assertTrue(gvtFont.canDisplay(THIN_SPACE));
        assertEquals(-1, gvtFont.canDisplayUpTo("1" + NARROW_NBSP + "1" + THIN_SPACE + "1"));
    }

    @Test
    public void unicodeSpaceIsNotDisplayableWithoutASpace() {
        Font font = mock(Font.class);
        assertFalse(new FOPGVTFont(font, null).canDisplay(NARROW_NBSP));
    }

    @Test
    public void otherMissingCharactersAreStillMissing() {
        Font font = mock(Font.class);
        when(font.hasChar(eq(' '))).thenReturn(true);
        assertFalse(new FOPGVTFont(font, null).canDisplay('x'));
    }

    @Test
    public void missingUnicodeSpacesUseTheSpaceGlyphAtTheirOwnWidth() {
        FontMetrics metrics = mock(FontMetrics.class);
        when(metrics.getWidth(eq(1), eq(FONT_SIZE))).thenReturn(10000000); // 'A', 10pt
        when(metrics.getWidth(eq(2), eq(FONT_SIZE))).thenReturn(4000000);  // ' ', 4pt
        Font font = mock(Font.class);
        when(font.getFontMetrics()).thenReturn(metrics);
        when(font.getFontSize()).thenReturn(FONT_SIZE);
        when(font.hasChar(eq('A'))).thenReturn(true);
        when(font.hasChar(eq(' '))).thenReturn(true);
        when(font.mapChar(eq('A'))).thenReturn((char) 1);
        when(font.mapChar(eq(' '))).thenReturn((char) 2);
        when(font.mapChar(eq(NARROW_NBSP))).thenReturn((char) 0); // not in the font: '#'
        when(font.mapChar(eq(THIN_SPACE))).thenReturn((char) 0);  // not in the font: '#'
        when(font.getCharWidth(eq(NARROW_NBSP))).thenReturn(2000); // half a space
        when(font.getCharWidth(eq(THIN_SPACE))).thenReturn(1000);  // a fifth of an em
        FOPGVTFont gvtFont = mock(FOPGVTFont.class);
        when(gvtFont.getFont()).thenReturn(font);
        when(gvtFont.getLineMetrics(anyInt())).thenReturn(
                new GVTLineMetrics(8, 0, null, 4, 0, 0, 0, 0, 0, 0, 0, 0, 0));

        String text = "A" + NARROW_NBSP + "A" + THIN_SPACE + "A";
        FOPGVTGlyphVector glyphs = new FOPGVTGlyphVector(gvtFont, new StringCharacterIterator(text), null);
        glyphs.performDefaultLayout();

        assertEquals(1, glyphs.getGlyphCode(0));
        assertEquals(2, glyphs.getGlyphCode(1));
        assertEquals(1, glyphs.getGlyphCode(2));
        assertEquals(2, glyphs.getGlyphCode(3));
        assertEquals(1, glyphs.getGlyphCode(4));
        assertEquals(new Point2D.Float(10, 0), glyphs.getGlyphPosition(1));
        assertEquals(new Point2D.Float(12, 0), glyphs.getGlyphPosition(2));
        assertEquals(new Point2D.Float(22, 0), glyphs.getGlyphPosition(3));
        assertEquals(new Point2D.Float(23, 0), glyphs.getGlyphPosition(4));
    }
}
