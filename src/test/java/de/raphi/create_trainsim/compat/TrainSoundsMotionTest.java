package de.raphi.create_trainsim.compat;

import org.junit.Test;
import static org.junit.Assert.*;
import static de.raphi.create_trainsim.compat.TrainSoundsMotion.*;

public class TrainSoundsMotionTest {
    @Test
    public void coastingUsesNeutralLoadRegardlessOfSpeedChange() {
        assertEquals(Mode.COASTING, mode(true, true, false, false, false, false, false));
        assertEquals(0, load(Mode.COASTING, -1), 0);
        assertEquals(0, load(Mode.COASTING, 0), 0);
        assertEquals(0, load(Mode.COASTING, 1), 0);
    }

    @Test
    public void poweredTrainNeverSoundsLikeBrakingWithoutBrakes() {
        assertEquals(Mode.POWERED, mode(true, true, false, false, false, false, true));
        assertEquals(0, load(Mode.POWERED, -0.5f), 0);
        assertEquals(0, load(Mode.POWERED, 0), 0);
        assertEquals(0.5f, load(Mode.POWERED, 0.5f), 0);
    }

    @Test
    public void brakingAndUnmodifiedTrainsKeepTheirMotionSignal() {
        assertEquals(Mode.UNCHANGED, mode(true, true, false, false, false, true, false));
        assertEquals(Mode.UNCHANGED, mode(true, true, false, false, false, true, true));
        for (float load : new float[] { -1, 0, 1 }) {
            assertEquals(load, load(Mode.UNCHANGED, load), 0);
        }
    }

    @Test
    public void schedulesAndNavigationAreOnlyBypassedWhenNotManuallyControlled() {
        assertEquals(Mode.UNCHANGED, mode(false, false, true, false, false, false, false));
        assertEquals(Mode.UNCHANGED, mode(true, false, false, false, true, false, false));
        assertEquals(Mode.COASTING, mode(true, false, true, true, false, false, false));
        assertEquals(Mode.COASTING, mode(true, true, true, false, true, false, false));
    }

    @Test
    public void mainSwitchMutesManualAndUnscheduledTrains() {
        assertEquals(Mode.MUTED, mode(false, true, true, false, false, true, true));
        assertEquals(Mode.MUTED, mode(false, false, true, true, false, false, false));
        assertEquals(Mode.MUTED, mode(false, false, false, false, true, false, false));
        assertEquals(0, load(Mode.MUTED, 1), 0);
    }

    @Test
    public void mainSwitchFadeIsGradualAndCanReverse() {
        assertEquals(0, fade(-1, false), 0);
        assertEquals(1, fade(-1, true), 0);
        float volume = 1;
        for (int i = 0; i < 10; i++) volume = fade(volume, false);
        assertEquals(0.5f, volume, 0.00001);
        for (int i = 0; i < 10; i++) volume = fade(volume, true);
        assertEquals(1, volume, 0.00001);
        for (int i = 0; i < 21; i++) volume = fade(volume, false);
        assertEquals(0, volume, 0);
        for (int i = 0; i < 20; i++) volume = fade(volume, true);
        assertEquals(1, volume, 0.00001);
    }

    @Test
    public void pitchFollowsTheSwitchFadeInBothDirections() {
        assertEquals(1, pitch(1), 0.00001);
        assertEquals(0.6f, pitch(0), 0.00001);
        float fade = 1;
        float previousPitch = pitch(fade);
        for (int i = 0; i < 10; i++) {
            fade = fade(fade, false);
            assertTrue(pitch(fade) < previousPitch);
            previousPitch = pitch(fade);
        }
        assertEquals(0.8f, previousPitch, 0.00001);
        fade = fade(fade, true);
        assertTrue(pitch(fade) > previousPitch);
    }
}
