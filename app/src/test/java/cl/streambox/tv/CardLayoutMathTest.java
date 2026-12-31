package cl.streambox.tv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class CardLayoutMathTest {
    @Test
    public void gridIsFourColumnsOfCardsWithDesignGaps() {
        assertEquals(4, CardLayoutMath.GRID_COLUMNS);
        assertEquals(231, CardLayoutMath.CARD_WIDTH_DP);
        assertEquals(12, CardLayoutMath.COLUMN_GAP_DP);
        assertEquals(960, CardLayoutMath.GRID_WIDTH_DP);
        assertEquals(243, CardLayoutMath.columnPitchDp());
        assertEquals(240, CardLayoutMath.cellWidthDp());
    }

    @Test
    public void cardsStartOnTheColumnPitchInsideTheGrid() {
        for (int column = 0; column < CardLayoutMath.GRID_COLUMNS; column++) {
            int cellStart = column * CardLayoutMath.cellWidthDp();
            int cardLeft = cellStart + CardLayoutMath.insetLeftDp(column);
            assertEquals(243 * column, cardLeft);
            assertTrue(CardLayoutMath.insetLeftDp(column) >= 0);
        }
    }

    @Test
    public void insetsFillEachCellAroundItsCard() {
        for (int column = 0; column < CardLayoutMath.GRID_COLUMNS; column++) {
            int inside = CardLayoutMath.insetLeftDp(column)
                    + CardLayoutMath.CARD_WIDTH_DP
                    + CardLayoutMath.insetRightDp(column);
            assertEquals(CardLayoutMath.cellWidthDp(), inside);
            assertTrue(CardLayoutMath.insetRightDp(column) >= 0);
        }
        assertEquals(0, CardLayoutMath.insetLeftDp(0));
        assertEquals(0, CardLayoutMath.insetRightDp(3));
    }

    @Test
    public void lastColumnEndsExactlyAtTheRightEdgeOfTheGrid() {
        int lastLeft = 3 * CardLayoutMath.columnPitchDp();
        assertEquals(CardLayoutMath.GRID_WIDTH_DP, lastLeft + CardLayoutMath.CARD_WIDTH_DP);
    }

    @Test
    public void gridStartsAtTheRoomShellPositionWithRoomForFocusGrowth() {
        // Rail 217 + gap 28 + margen 35 = 280; la vista empieza 9 dp antes (271) para que la
        // tarjeta con foco (crece 3,5 % a cada lado, ~4 dp) no se corte.
        assertEquals(280, CardLayoutMath.GRID_LEFT_DP);
        assertEquals(271, CardLayoutMath.GRID_VIEW_LEFT_DP);
        assertEquals(CardLayoutMath.GRID_LEFT_DP, CardLayoutMath.GRID_VIEW_LEFT_DP
                + CardLayoutMath.GRID_SIDE_PAD_DP);
        assertEquals(CardLayoutMath.GRID_WIDTH_DP + 18, CardLayoutMath.GRID_VIEW_WIDTH_DP);
        assertTrue(CardLayoutMath.GRID_SIDE_PAD_DP >= 9);
        assertEquals(35 + 217 + 28, CardLayoutMath.GRID_LEFT_DP);
    }

    @Test
    public void thumbnailIsSixteenByNineOfTheCardWidth() {
        assertEquals(130, CardLayoutMath.THUMB_HEIGHT_DP);
        assertEquals(130, CardLayoutMath.thumbnailHeight(231));
        assertEquals(1, CardLayoutMath.thumbnailHeight(0));
    }

    @Test
    public void cardIncludesNameAndMetaBelowTheThumbnail() {
        assertEquals(170, CardLayoutMath.CARD_HEIGHT_DP);
        assertEquals(177, CardLayoutMath.ROW_STRIDE_DP);
        assertEquals(CardLayoutMath.THUMB_HEIGHT_DP + CardLayoutMath.NAME_TOP_DP
                + CardLayoutMath.NAME_LINE_DP + CardLayoutMath.SIZE_TOP_DP
                + CardLayoutMath.SIZE_LINE_DP, CardLayoutMath.CARD_HEIGHT_DP);
    }

    @Test
    public void threeFullRowsFitBetweenTopBarAndHintBar() {
        int chrome = CardLayoutMath.TOPBAR_HEIGHT_DP + CardLayoutMath.HINTBAR_HEIGHT_DP;
        int available = CardLayoutMath.SCREEN_HEIGHT_DP - chrome;
        int rows = 3 * CardLayoutMath.ROW_STRIDE_DP;
        assertEquals(631, available);
        assertEquals(531, rows);
        // La vista de la grilla (padding superior + tres filas) cabe entera antes de la HintBar.
        assertEquals(7 + rows, CardLayoutMath.GRID_VIEW_HEIGHT_DP);
        assertTrue(CardLayoutMath.GRID_TOP_DP + CardLayoutMath.GRID_VIEW_HEIGHT_DP
                <= CardLayoutMath.SCREEN_HEIGHT_DP - CardLayoutMath.HINTBAR_HEIGHT_DP);
        assertEquals(685, CardLayoutMath.GRID_TOP_DP + CardLayoutMath.GRID_VIEW_HEIGHT_DP);
        // Entre la TopBar y la grilla queda el héroe compacto (~66 dp) y la línea de sección.
        assertTrue(CardLayoutMath.GRID_TOP_DP - CardLayoutMath.TOPBAR_HEIGHT_DP >= 66);
        assertTrue(rows + CardLayoutMath.GRID_TOP_PAD_DP <= available);
    }

    @Test
    public void firstCardLeavesHeadroomForTheFocusedCard() {
        int firstCardTop = CardLayoutMath.GRID_TOP_DP + CardLayoutMath.GRID_TOP_PAD_DP;
        assertEquals(154, firstCardTop);
        // La tarjeta con foco crece 3,5 % sobre su miniatura de 130 dp (~4,6 dp) y sube 2 dp.
        int growth = (int) Math.ceil(CardLayoutMath.THUMB_HEIGHT_DP * 0.035f) + 2;
        assertTrue(growth <= CardLayoutMath.GRID_TOP_PAD_DP);
        assertTrue(firstCardTop - growth >= CardLayoutMath.GRID_TOP_DP);
    }

    @Test
    public void lastVisibleRowEndsInsideTheViewAndTheFourthRowStaysOut() {
        int pad = CardLayoutMath.GRID_TOP_PAD_DP;
        int stride = CardLayoutMath.ROW_STRIDE_DP;
        int thirdRowBottom = pad + 2 * stride + CardLayoutMath.CARD_HEIGHT_DP;
        assertTrue(thirdRowBottom + CardLayoutMath.ROW_GAP_DP <= CardLayoutMath.GRID_VIEW_HEIGHT_DP);
        assertEquals(538, CardLayoutMath.GRID_VIEW_HEIGHT_DP);
        int fourthRowTop = pad + 3 * stride;
        assertTrue(fourthRowTop >= CardLayoutMath.GRID_VIEW_HEIGHT_DP);
        assertEquals(CardLayoutMath.GRID_VIEW_HEIGHT_DP, fourthRowTop);
    }

    @Test
    public void columnFillsRowByRow() {
        assertEquals(0, CardLayoutMath.columnOf(0));
        assertEquals(3, CardLayoutMath.columnOf(3));
        assertEquals(0, CardLayoutMath.columnOf(4));
        assertEquals(2, CardLayoutMath.columnOf(10));
    }

    @Test
    public void leftEdgeIsOnlyTheFirstColumnOfTheFourColumnGrid() {
        assertTrue(CardLayoutMath.isFirstColumn(0));
        assertTrue(CardLayoutMath.isFirstColumn(4));
        assertTrue(CardLayoutMath.isFirstColumn(8));
        assertFalse(CardLayoutMath.isFirstColumn(3));
        assertFalse(CardLayoutMath.isFirstColumn(6));
        assertFalse(CardLayoutMath.isFirstColumn(-1));
    }
}
