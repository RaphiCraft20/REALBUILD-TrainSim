package de.raphi.create_trainsim.controller;

import com.electronwill.nightconfig.core.CommentedConfig;
import de.raphi.create_trainsim.physics.RailAdhesion;
import net.minecraft.world.biome.Biome;
import org.junit.Test;
import net.minecraftforge.common.ForgeConfigSpec;
import static org.junit.Assert.*;

public class TrainCoastingPhysicsTest {
    @Test
    public void flatAndHillsAffectBothDirections() {
        double flat = coast(0.2, 0);
        assertTrue(flat > 0 && flat < 0.2);
        assertTrue(coast(0.2, 0.2) < flat);
        assertTrue(coast(0.2, -0.05) > flat);
        assertTrue(coast(0.2, -0.2) > 0.2);

        assertEquals(-flat, coast(-0.2, 0), 1e-12);
        assertEquals(-coast(0.2, 0.2), coast(-0.2, -0.2), 1e-12);
        assertEquals(-coast(0.2, -0.2), coast(-0.2, 0.2), 1e-12);
    }

    @Test
    public void rollingResistanceAloneCannotReverseOrMoveATrain() {
        assertEquals(0, coast(0.00001, 0), 0);
        assertEquals(0, coast(-0.00001, 0), 0);
        assertEquals(0, coast(0, 0), 0);
    }

    @Test
    public void gravityStartsRollbackAndReversesAnUphillTrainInBothDirections() {
        assertTrue(coast(0, 0.2) < 0);
        assertEquals(-coast(0, 0.2), coast(0, -0.2), 1e-12);
        assertTrue(coast(0.00001, 0.3) < 0);
        assertTrue(coast(-0.00001, -0.3) > 0);
        assertTrue(poweredTick(0, 0.1, 0.2) < 0);
        assertTrue(poweredTick(0, -0.1, -0.2) > 0);
    }

    @Test
    public void shallowDownhillRollDoesNotOscillateAtZero() {
        for (double slope : new double[] { -0.01, 0.01 }) {
            double speed = 0;
            for (int tick = 0; tick < 100; tick++) {
                speed = coast(speed, slope);
                assertTrue(speed * slope < 0);
            }
        }
    }

    @Test
    public void insufficientUphillPowerContinuesRollingBack() {
        for (double direction : new double[] { -1, 1 }) {
            double speed = 0;
            for (int tick = 0; tick < 100; tick++) {
                double countering = speed * direction < 0 ? 2 : 1;
                speed += direction * 0.2 * countering / 400;
                speed = TrainCoastingPhysics.applyPoweredGradient(speed, direction * 0.1, 5, 0.8, direction);
            }
            assertTrue(speed * direction < -0.005);
        }
    }

    @Test
    public void brakingHoldsFromRestUnlessTheGradeOverpowersIt() {
        for (double slope : new double[] { -0.2, 0.2 }) {
            assertEquals(0, TrainCoastingPhysics.applyBrakedGradient(0, slope, 1.3, 0.8, 0.2), 0);
            assertTrue(TrainCoastingPhysics.applyBrakedGradient(0, slope, 1.3, 0.8, 0.1) * slope < 0);
            double speed = -Math.signum(slope) * 0.1;
            for (int tick = 0; tick < 1500; tick++) {
                speed = TrainCoastingPhysics.brake(speed, 0.2);
                speed = TrainCoastingPhysics.applyBrakedGradient(speed, slope, 1.3, 0.8, 0.2);
            }

            assertEquals(0, speed, 0);
        }
        assertEquals(0, TrainCoastingPhysics.brake(0.0001, 1), 0);
        assertEquals(0, TrainCoastingPhysics.brake(-0.0001, 1), 0);
    }

    @Test
    public void fastAndMagneticBrakesUseFullServiceAndOverrideLowGrip() {
        for (double full : new double[] { RailAdhesion.braking(1, 0.01), 1, 3 }) {
            double service = Math.min(0.5, full);
            assertEquals(service, TrainAccelerationCalculator.brakeDeceleration(0.5, service, full, 0, 0, 0), 0);
            assertEquals(full * 1.5,
                TrainAccelerationCalculator.brakeDeceleration(1.5, full, full, 0, 0, 0), 1e-12);
            assertEquals(Math.max(2.73, full * 1.5),
                TrainAccelerationCalculator.brakeDeceleration(2, full, full, 0, 0, 0), 1e-12);
        }
    }

    @Test
    public void magneticBrakingMeetsMinimumOnSlopesAndDoesNotReverse() {
        for (double effect : new double[] { 0.8, 9.80665, 20 }) {
            for (double direction : new double[] { -1, 1 }) {
                for (double slope : new double[] { -0.5, 0, 0.5 }) {
                    for (double full : new double[] { 0.1, 3 }) {
                        double brake = TrainAccelerationCalculator.brakeDeceleration(2, full, full,
                            slope, effect, effect);
                        double speed = direction * 0.5;
                        double actualBrake = TrainAccelerationCalculator.brakingAcceleration(brake,
                            TrainControllerState.BrakeMode.MAGNETIC) * 400.0;
                        double next = TrainCoastingPhysics.brake(speed, actualBrake);
                        next = TrainAccelerationCalculator.emergencyGradient(next, slope, effect, effect, brake);
                        assertTrue((Math.abs(speed) - Math.abs(next)) * 400 >= 2.73 - 1e-10);
                        double almostStopped = direction * 0.00001;
                        assertEquals(0, TrainAccelerationCalculator.emergencyGradient(
                            almostStopped, direction * 0.5, effect, effect, brake), 0);
                        assertEquals(0, TrainAccelerationCalculator.emergencyGradient(
                            0, slope, effect, effect, brake), 0);
                    }
                }
            }
        }
    }

    @Test
    public void effectsAreIndependentlyTunableRelativeToPreviousStrength() {
        double previousUphill = TrainCoastingPhysics.coast(0.2, 0.2, 1, 1);
        double previousDownhill = TrainCoastingPhysics.coast(0.2, -0.2, 1, 1);
        assertTrue(coast(0.2, 0.2) < previousUphill);
        assertTrue(coast(0.2, -0.2) < previousDownhill);
        assertEquals(coast(0.2, 0), TrainCoastingPhysics.coast(0.2, 0.2, 0, 0.8), 1e-12);
        assertEquals(coast(0.2, 0), TrainCoastingPhysics.coast(0.2, -0.2, 1.3, 0), 1e-12);
        assertEquals(coast(-0.2, 0), TrainCoastingPhysics.coast(-0.2, -0.2, 0, 0.8), 1e-12);
        assertEquals(coast(-0.2, 0), TrainCoastingPhysics.coast(-0.2, 0.2, 1.3, 0), 1e-12);
    }

    @Test
    public void poweredUphillCanSlowBalanceOrAccelerateInEitherDirection() {
        double low = poweredTick(0.2, 0.1, 0.2);
        double balanced = poweredTick(0.2, 0.1, 0.5);
        double high = poweredTick(0.2, 0.1, 0.8);
        assertTrue(low < 0.2);
        assertEquals(0.2, balanced, 1e-12);
        assertTrue(high > 0.2);
        assertEquals(-low, poweredTick(-0.2, -0.1, -0.2), 1e-12);
        assertEquals(-balanced, poweredTick(-0.2, -0.1, -0.5), 1e-12);
        assertEquals(-high, poweredTick(-0.2, -0.1, -0.8), 1e-12);
    }

    @Test
    public void poweredGradientPreservesFlatAccelerationAndSupportsDownhill() {
        assertEquals(0.2 + 0.2 / 400, poweredTick(0.2, 0, 0.2), 1e-12);
        assertTrue(poweredTick(0.2, -0.1, 0.2) > poweredTick(0.2, 0, 0.2));
        assertEquals(-poweredTick(0.2, -0.1, 0.2), poweredTick(-0.2, 0.1, -0.2), 1e-12);
        assertTrue(poweredTick(0, 0.1, 0.2) < 0);
        assertTrue(poweredTick(0, -0.1, -0.2) > 0);
        assertTrue(poweredTick(0, 0.1, 0.8) > 0);
        assertEquals(0.2 + 0.2 / 400,
            TrainCoastingPhysics.applyPoweredGradient(0.2 + 0.2 / 400, 0.1, 0, 0.8), 1e-12);
    }

    @Test
    public void configurationAcceptsStrongerHillEffects() throws ReflectiveOperationException {
        var field = TrainPhysicsConfig.class.getDeclaredField("SPEC");
        field.setAccessible(true);
        ForgeConfigSpec spec = (ForgeConfigSpec) field.get(null);
        for (String key : new String[] { "physics.uphillEffect", "physics.downhillEffect" }) {
            ForgeConfigSpec.ValueSpec value = spec.getSpec().get(key);
            assertTrue(value.test(10.0));
            assertTrue(value.test(20.0));
            assertFalse(value.test(20.1));
        }
        double before = TrainCoastingPhysics.applyPoweredGradient(0.2, 0.1, 5, 0.8);
        double stronger = TrainCoastingPhysics.applyPoweredGradient(0.2, 0.1, 10, 0.8);
        assertTrue(stronger < before);
    }

    @Test
    public void adhesionConfigurationHasSafeRangesAndDefaults() throws ReflectiveOperationException {
        var field = TrainPhysicsConfig.class.getDeclaredField("SPEC");
        field.setAccessible(true);
        ForgeConfigSpec spec = (ForgeConfigSpec) field.get(null);
        ForgeConfigSpec.ValueSpec dry = spec.getSpec().get("physics.dryAdhesion");
        assertEquals(0.25, dry.getDefault());
        assertTrue(dry.test(0.01));
        assertTrue(dry.test(1.0));
        assertFalse(dry.test(0.0));
        assertFalse(dry.test(1.01));
        ForgeConfigSpec.ValueSpec snow = spec.getSpec().get("physics.snowGripLossPercent");
        assertEquals(80, snow.getDefault());
        assertTrue(snow.test(0));
        assertTrue(snow.test(95));
        assertFalse(snow.test(-1));
        assertFalse(snow.test(96));
    }

    @Test
    public void configuredValuesControlWeatherGrip() throws ReflectiveOperationException {
        var field = TrainPhysicsConfig.class.getDeclaredField("SPEC");
        field.setAccessible(true);
        ForgeConfigSpec spec = (ForgeConfigSpec) field.get(null);
        CommentedConfig config = CommentedConfig.inMemory();
        spec.correct(config);
        config.set("physics.dryAdhesion", 0.1);
        config.set("physics.rainGripLossPercent", 50);
        config.set("physics.snowGripLossPercent", 90);
        assertTrue(spec.isCorrect(config));
        double dry = config.get("physics.dryAdhesion");
        int rain = config.get("physics.rainGripLossPercent");
        int snow = config.get("physics.snowGripLossPercent");
        assertEquals(0.1, RailAdhesion.forWeather(false, true, Biome.Precipitation.NONE, dry, rain, snow), 1e-12);
        assertEquals(0.05, RailAdhesion.forWeather(true, true, Biome.Precipitation.RAIN, dry, rain, snow), 1e-12);
        assertEquals(0.01, RailAdhesion.forWeather(true, true, Biome.Precipitation.SNOW, dry, rain, snow), 1e-12);
    }

    private static double poweredTick(double speed, double gradient, double acceleration) {
        return TrainCoastingPhysics.applyPoweredGradient(speed + acceleration / 400, gradient, 5, 0.8);
    }

    private static double coast(double speed, double gradient) {
        return TrainCoastingPhysics.coast(speed, gradient, 1.3, 0.8);
    }
}
