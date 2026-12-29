package com.oliver.erydon.client;

import org.junit.jupiter.api.Test;
import com.mojang.blaze3d.platform.InputConstants;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ErydonPropertyPickGestureTest {
    @Test
    void onlyACtrlCPressStartsAConfiguredPick() {
        assertTrue(ErydonPropertyPickGesture.isCopyPress(InputConstants.KEY_C, InputConstants.PRESS, InputConstants.MOD_CONTROL));
        assertFalse(ErydonPropertyPickGesture.isCopyPress(InputConstants.KEY_LCONTROL, InputConstants.PRESS, InputConstants.MOD_CONTROL));
        assertFalse(ErydonPropertyPickGesture.isCopyPress(InputConstants.KEY_LCONTROL, InputConstants.RELEASE, 0));
        assertFalse(ErydonPropertyPickGesture.isCopyPress(InputConstants.KEY_C, InputConstants.PRESS, 0));
        assertFalse(ErydonPropertyPickGesture.isCopyPress(InputConstants.KEY_C, InputConstants.REPEAT, InputConstants.MOD_CONTROL));
        assertFalse(ErydonPropertyPickGesture.isCopyPress(InputConstants.KEY_C, InputConstants.RELEASE, InputConstants.MOD_CONTROL));
        for (int modifier : new int[]{ InputConstants.MOD_SHIFT, InputConstants.MOD_ALT, InputConstants.MOD_SUPER }) {
            assertFalse(ErydonPropertyPickGesture.isCopyPress(InputConstants.KEY_C, InputConstants.PRESS, InputConstants.MOD_CONTROL | modifier));
        }
    }
}
