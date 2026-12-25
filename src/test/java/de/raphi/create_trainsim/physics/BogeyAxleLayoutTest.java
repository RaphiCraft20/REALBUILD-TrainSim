package de.raphi.create_trainsim.physics;

import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class BogeyAxleLayoutTest {
    @Test
    public void recognizesCreateAndSteamRailsAxleLayouts() {
        assertEquals(2, BogeyAxleLayout.axleCount("create", "standard", "standard", false));
        assertEquals(1, BogeyAxleLayout.axleCount("create", "standard", "standard", true));
        assertEquals(1, BogeyAxleLayout.axleCount("railways", "singleaxle", "singleaxles", false));
        assertEquals(3, BogeyAxleLayout.axleCount("railways", "radial", "tripleaxles", false));
        assertEquals(6, BogeyAxleLayout.axleCount("railways", "large_create_style_0_12_0", "sextupleaxles", true));
        assertEquals(2, BogeyAxleLayout.axleCount("railways", "narrow_default", "standard", false));
        assertEquals(1, BogeyAxleLayout.axleCount("railways", "narrow_default", "standard", true));
        assertEquals(2, BogeyAxleLayout.axleCount("railways", "monobogey", "monobogey", false));
        assertEquals(0, BogeyAxleLayout.axleCount("other", "custom", "standard", false));
    }

    @Test
    public void selectsBogeysContainingDrivenAxles() {
        assertEquals(1, BogeyAxleLayout.slippingBogeys(Set.of(1, 2), 2, 3));
        assertEquals(2, BogeyAxleLayout.slippingBogeys(Set.of(3, 5), 2, 3));
        assertEquals(3, BogeyAxleLayout.slippingBogeys(Set.of(2, 3), 2, 3));
        assertEquals(0, BogeyAxleLayout.slippingBogeys(Set.of(6), 2, 3));
        assertEquals(0, BogeyAxleLayout.slippingBogeys(Set.of(2), 0, 3));
        assertEquals(1, BogeyAxleLayout.slippingBogeys(Set.of(1), 2, 0));
    }

    @Test
    public void animationOnlyAddsRotationToSelectedBogeyAndDirection() {
        assertEquals(0.3, BogeyAxleLayout.animationDistance(0.1, 1, true), 1e-12);
        assertEquals(0.1, BogeyAxleLayout.animationDistance(0.1, 1, false), 0);
        assertEquals(-0.3, BogeyAxleLayout.animationDistance(-0.1, 2 | 4, false), 1e-12);
        assertEquals(0.1, BogeyAxleLayout.animationDistance(0.1, 0, true), 0);
    }
}
