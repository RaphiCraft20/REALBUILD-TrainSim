package de.raphi.create_trainsim.physics;

import java.util.Map;
import java.util.Set;
import net.minecraft.world.biome.Biome;
import org.junit.Test;
import static org.junit.Assert.*;

public class RailAdhesionTest {
    @Test
    public void precipitationRequiresRainExposureAndAReceivingBiome() {
        assertEquals(0.4, RailAdhesion.forWeather(false, true, Biome.Precipitation.RAIN, 0.4, 95, 80), 0);
        assertEquals(0.4, RailAdhesion.forWeather(true, false, Biome.Precipitation.SNOW, 0.4, 68, 95), 0);
        assertEquals(0.4, RailAdhesion.forWeather(true, true, Biome.Precipitation.NONE, 0.4, 95, 95), 0);
    }

    @Test
    public void configurableRainGripAffectsSlipAndBraking() {
        double dry = RailAdhesion.forWeather(true, true, Biome.Precipitation.RAIN, 0.25, 0, 80);
        double defaultRain = RailAdhesion.forWeather(true, true, Biome.Precipitation.RAIN, 0.25, 68, 80);
        double heavyRain = RailAdhesion.forWeather(true, true, Biome.Precipitation.RAIN, 0.25, 95, 80);
        assertEquals(RailAdhesion.DRY, dry, 0);
        assertEquals(RailAdhesion.RAIN, defaultRain, 1e-12);
        assertEquals(0.0125, heavyRain, 1e-12);

        VehiclePhysics engine = new VehiclePhysics(true, 40, 1500, 80, 20, Set.of(1, 2), Map.of());
        assertFalse(engine.tractionWithSlip(0, dry, 1).slipping());
        assertTrue(engine.tractionWithSlip(0, defaultRain, 1).slipping());
        assertTrue(engine.tractionWithSlip(0, heavyRain, 1).forceKn()
            < engine.tractionWithSlip(0, defaultRain, 1).forceKn());
        assertEquals(1, RailAdhesion.braking(1, dry), 0);
        assertEquals(0.784532, RailAdhesion.braking(1, defaultRain), 1e-9);
        assertEquals(0.122583125, RailAdhesion.braking(1, heavyRain), 1e-9);
    }

    @Test
    public void configurableSnowAndDryGripAffectSlipAndBraking() {
        double normal = RailAdhesion.forWeather(false, true, Biome.Precipitation.SNOW, 0.25, 68, 80);
        double lowDry = RailAdhesion.forWeather(false, true, Biome.Precipitation.SNOW, 0.1, 68, 80);
        double defaultSnow = RailAdhesion.forWeather(true, true, Biome.Precipitation.SNOW, 0.25, 68, 80);
        double noSnowEffect = RailAdhesion.forWeather(true, true, Biome.Precipitation.SNOW, 0.25, 95, 0);
        double heavySnow = RailAdhesion.forWeather(true, true, Biome.Precipitation.SNOW, 0.25, 0, 95);
        assertEquals(RailAdhesion.SNOW, defaultSnow, 1e-12);
        assertEquals(normal, noSnowEffect, 0);
        assertEquals(0.0125, heavySnow, 1e-12);
        assertEquals(0.02, RailAdhesion.forWeather(true, true, Biome.Precipitation.SNOW, 0.1, 68, 80), 1e-12);
        assertEquals(0.032, RailAdhesion.forWeather(true, true, Biome.Precipitation.RAIN, 0.1, 68, 80), 1e-12);

        VehiclePhysics engine = new VehiclePhysics(true, 40, 1500, 80, 20, Set.of(1, 2), Map.of());
        assertFalse(engine.tractionWithSlip(0, normal, 1).slipping());
        assertTrue(engine.tractionWithSlip(0, lowDry, 1).slipping());
        assertTrue(engine.tractionWithSlip(0, defaultSnow, 1).slipping());
        assertTrue(engine.tractionWithSlip(0, heavySnow, 1).forceKn()
            < engine.tractionWithSlip(0, defaultSnow, 1).forceKn());
        assertEquals(0.980665, RailAdhesion.braking(1, lowDry), 1e-9);
        assertEquals(0.4903325, RailAdhesion.braking(1, defaultSnow), 1e-9);
        assertEquals(0.122583125, RailAdhesion.braking(1, heavySnow), 1e-9);
    }

    @Test
    public void poweredAxlesUseTheGripOfTheirOwnBogeys() {
        RailAdhesion.Profile profile = new RailAdhesion.Profile(RailAdhesion.DRY, RailAdhesion.RAIN);
        assertEquals(RailAdhesion.DRY, profile.driven(Set.of(1, 2), 2, 2, true), 0);
        assertEquals(RailAdhesion.RAIN, profile.driven(Set.of(3, 4), 2, 2, true), 0);
        assertEquals((RailAdhesion.DRY + RailAdhesion.RAIN) / 2,
            profile.driven(Set.of(1, 3), 2, 2, true), 1e-12);
        assertEquals(RailAdhesion.RAIN, profile.driven(Set.of(9), 2, 2, true), 0);
        assertEquals(RailAdhesion.RAIN, profile.driven(Set.of(1), 0, 0, true), 0);
        assertEquals(RailAdhesion.DRY, profile.driven(Set.of(1), 0, 0, false), 0);
    }

    @Test
    public void rainAndSnowTriggerSlipAtLowerEffort() {
        VehiclePhysics engine = new VehiclePhysics(true, 40, 1500, 80, 20, Set.of(1, 2), Map.of());
        assertFalse(engine.tractionWithSlip(0, RailAdhesion.DRY, 1).slipping());
        VehiclePhysics.Traction wet = engine.tractionWithSlip(0, RailAdhesion.RAIN, 1);
        VehiclePhysics.Traction snow = engine.tractionWithSlip(0, RailAdhesion.SNOW, 1);
        assertTrue(wet.slipping());
        assertTrue(snow.slipping());
        assertTrue(snow.forceKn() < wet.forceKn());
        assertFalse(engine.tractionWithSlip(0, RailAdhesion.RAIN, 0.1).slipping());
    }

    @Test
    public void brakingIsLimitedByMassWeightedGripAndRequestedBrake() {
        RailAdhesion.Profile mixed = new RailAdhesion.Profile(RailAdhesion.DRY, RailAdhesion.SNOW);
        assertEquals((2 * RailAdhesion.DRY + 4 * RailAdhesion.SNOW) / 6,
            mixed.braking(2, 4, true), 1e-12);
        assertEquals((RailAdhesion.DRY + RailAdhesion.SNOW) / 2,
            mixed.braking(0, 0, true), 1e-12);
        assertEquals(1, RailAdhesion.braking(1, RailAdhesion.DRY), 0);
        assertEquals(0.784532, RailAdhesion.braking(1, RailAdhesion.RAIN), 1e-9);
        assertEquals(0.4903325, RailAdhesion.braking(1, RailAdhesion.SNOW), 1e-9);
        assertEquals(0.2, RailAdhesion.braking(0.2, RailAdhesion.SNOW), 0);
        assertEquals(0, RailAdhesion.braking(0, RailAdhesion.SNOW), 0);
    }
}
