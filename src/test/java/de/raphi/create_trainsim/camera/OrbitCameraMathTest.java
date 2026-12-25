package de.raphi.create_trainsim.camera;

import net.minecraft.util.math.Vec3d;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class OrbitCameraMathTest {
    @Test
    public void yawFollowsCarriageAndWrapsAcross180Degrees() {
        assertEquals(40, OrbitCameraMath.yaw(40, 0, 0), 0);
        assertEquals(10, OrbitCameraMath.yaw(40, 0, 30), 0);
        assertEquals(38, OrbitCameraMath.yaw(40, 179, -179), 0);
        assertEquals(42, OrbitCameraMath.yaw(40, -179, 179), 0);
    }

    @Test
    public void cameraTurnsInTheSameDirectionAsCreateCarriage() {
        Vec3d initial = Vec3d.fromPolar(0, 40);
        Vec3d rotated = new Vec3d(initial.z, initial.y, -initial.x);
        Vec3d camera = Vec3d.fromPolar(0, OrbitCameraMath.yaw(40, 0, 90));
        assertEquals(rotated.x, camera.x, 1e-6);
        assertEquals(rotated.z, camera.z, 1e-6);
    }

    @Test
    public void zoomSupportsBothDirectionsAndClampsDistance() {
        assertEquals(8.5, OrbitCameraMath.zoom(10, 1), 1e-9);
        assertEquals(10, OrbitCameraMath.zoom(8.5, -1), 1e-9);
        assertEquals(2, OrbitCameraMath.zoom(10, 100), 0);
        assertEquals(256, OrbitCameraMath.zoom(10, -100), 0);
    }
}
