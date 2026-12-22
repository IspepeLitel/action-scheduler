package com.ispepelitel.actionscheduler.editor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EditorFitTest {
    @Test
    void fullHdWithGuiScaleTwoOrThreeIsUnchanged() {
        assertEquals(1.0, EditorFit.scale(1920, 1080, 2), 1e-9);
        assertEquals(1.0, EditorFit.scale(1920, 1080, 3), 1e-9);
    }

    @Test
    void fullHdWithAutoScaleFourIsDrawnAsScaleThree() {
        assertEquals(0.75, EditorFit.scale(1920, 1080, 4), 1e-9);
    }

    @Test
    void laptopWithScaleThreeIsDrawnAsScaleTwo() {
        assertEquals(2.0 / 3.0, EditorFit.scale(1366, 768, 3), 1e-9);
    }

    @Test
    void smallDefaultWindowIsDrawnAtOnePixel() {
        assertEquals(0.5, EditorFit.scale(854, 480, 2), 1e-9);
    }

    @Test
    void tinyWindowStillGetsAFractionalScale() {
        double s = EditorFit.scale(480, 300, 1);
        assertEquals(Math.min(480 / 640.0, 300 / 360.0), s, 1e-9);
    }

    @Test
    void nonsenseInputDoesNothing() {
        assertEquals(1.0, EditorFit.scale(0, 0, 2), 1e-9);
        assertEquals(1.0, EditorFit.scale(1920, 1080, 0), 1e-9);
    }
}
