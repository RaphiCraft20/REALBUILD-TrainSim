package de.raphi.create_trainsim.physics;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.Test;
import static org.junit.Assert.*;

public class VehiclePhysicsGroupsTest {
    private static VehiclePhysics locomotive() {
        return new VehiclePhysics(true, 40, 1500, 80, 20, Set.of(1, 4),
            Map.of(VehiclePhysics.BrakeMode.P, 50.0));
    }

    private static VehiclePhysics wagon() {
        return new VehiclePhysics(false, 40, 0, 0, 0, Set.of(), Map.of());
    }

    private static List<VehiclePhysicsEntry> grouped() {
        List<VehiclePhysicsEntry> original = List.of(new VehiclePhysicsEntry(wagon(), null),
            new VehiclePhysicsEntry(wagon(), null), new VehiclePhysicsEntry(wagon(), null),
            new VehiclePhysicsEntry(wagon(), null));
        return VehiclePhysicsGroups.regroup(original, 0, 2, locomotive(),
            new int[] {1, 0, 2, 0, 1, 0}, UUID.randomUUID());
    }

    @Test
    public void groupedSectionsPersistAndCountOnce() {
        List<VehiclePhysicsEntry> saved = grouped().stream()
            .map(entry -> VehiclePhysicsEntry.read(entry.write())).toList();
        List<VehiclePhysicsGroups.Vehicle> vehicles = VehiclePhysicsGroups.vehicles(saved);
        assertEquals(2, vehicles.size());
        assertEquals(0, vehicles.get(0).first());
        assertEquals(3, vehicles.get(0).end());
        ConsistPhysics consist = new ConsistPhysics(vehicles.stream().map(VehiclePhysicsGroups.Vehicle::physics).toList());
        assertEquals(80, consist.massTonnes(), 0);
        assertEquals(1500, consist.powerKw(), 0);
        assertEquals(80, consist.startingEffortKn(), 0);
        assertEquals(50, consist.brakeWeightsTonnes().get(VehiclePhysics.BrakeMode.P), 0);
    }

    @Test
    public void splittingDiscardsOldGroupAndLeavesOtherVehiclesAlone() {
        List<VehiclePhysicsEntry> entries = grouped();
        List<VehiclePhysicsEntry> split = VehiclePhysicsGroups.regroup(entries, 1, 1, locomotive(),
            new int[] {2, 0}, null);
        assertNull(split.get(0).physics());
        assertEquals(locomotive(), split.get(1).physics());
        assertNull(split.get(1).group());
        assertNull(split.get(2).physics());
        assertEquals(wagon(), split.get(3).physics());
        assertNotNull(entries.get(0).physics());
    }

    @Test
    public void regroupingPartsOfTwoGroupsClearsBothOldGroups() {
        List<VehiclePhysicsEntry> entries = List.of(new VehiclePhysicsEntry(wagon(), null),
            new VehiclePhysicsEntry(wagon(), null), new VehiclePhysicsEntry(wagon(), null),
            new VehiclePhysicsEntry(wagon(), null));
        entries = VehiclePhysicsGroups.regroup(entries, 0, 1, locomotive(),
            new int[] {2, 0, 2, 0}, UUID.randomUUID());
        entries = VehiclePhysicsGroups.regroup(entries, 2, 3, locomotive(),
            new int[] {2, 0, 2, 0}, UUID.randomUUID());
        entries = VehiclePhysicsGroups.regroup(entries, 1, 2, locomotive(),
            new int[] {2, 0, 2, 0}, UUID.randomUUID());
        assertNull(entries.get(0).physics());
        assertNotNull(entries.get(1).group());
        assertEquals(entries.get(1).group().id(), entries.get(2).group().id());
        assertNull(entries.get(3).physics());
        assertEquals(3, VehiclePhysicsGroups.vehicles(entries).size());
    }

    @Test
    public void rejectsBrokenGroupsAndInvalidAxles() {
        List<VehiclePhysicsEntry> entries = grouped();
        List<VehiclePhysicsEntry> broken = new ArrayList<>(entries);
        broken.set(1, new VehiclePhysicsEntry(wagon(), entries.get(1).group()));
        assertThrows(IllegalArgumentException.class, () -> VehiclePhysicsGroups.vehicles(broken));
        assertThrows(IllegalArgumentException.class, () -> VehiclePhysicsGroups.vehicles(entries.subList(1, 4)));
        assertThrows(IllegalArgumentException.class, () -> VehiclePhysicsGroups.regroup(entries, 0, 1, locomotive(),
            new int[] {1, 0, 1, 0}, UUID.randomUUID()));
        assertEquals(2, VehiclePhysicsGroups.vehicles(entries).size());
    }

    @Test
    public void groupedBogeysUseTheirOwnGripAndGloballyNumberedAxles() {
        List<VehiclePhysicsGroups.Grip> grip = List.of(
            new VehiclePhysicsGroups.Grip(1, 0, new RailAdhesion.Profile(0.25, 0.25)),
            new VehiclePhysicsGroups.Grip(2, 0, new RailAdhesion.Profile(0.05, 0.05)),
            new VehiclePhysicsGroups.Grip(1, 0, new RailAdhesion.Profile(0.05, 0.05)));
        double driven = VehiclePhysicsGroups.drivenGrip(grip, locomotive().drivenAxles());
        assertEquals(0.15, driven, 1e-12);
        VehiclePhysics.Traction traction = locomotive().tractionWithSlip(0, driven, 1);
        assertTrue(traction.slipping());
        assertEquals(44.129925, traction.forceKn(), 1e-9);
        assertEquals(0.1, VehiclePhysicsGroups.brakingGrip(grip), 1e-12);
        assertEquals(0.980665, RailAdhesion.braking(1, VehiclePhysicsGroups.brakingGrip(grip)), 1e-9);
        assertEquals(1, VehiclePhysicsGroups.slippingBogeys(Set.of(1, 4), 0, 1, 0));
        assertEquals(0, VehiclePhysicsGroups.slippingBogeys(Set.of(1, 4), 1, 2, 0));
        assertEquals(1, VehiclePhysicsGroups.slippingBogeys(Set.of(1, 4), 3, 1, 0));
        assertEquals(2, VehiclePhysicsGroups.slippingBogeys(Set.of(3), 0, 2, 2));
    }
}
