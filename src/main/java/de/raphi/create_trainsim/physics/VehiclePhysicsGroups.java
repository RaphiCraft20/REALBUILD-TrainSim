package de.raphi.create_trainsim.physics;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class VehiclePhysicsGroups {
    public record Vehicle(int first, int end, VehiclePhysics physics) {
    }

    public record Grip(int firstAxles, int secondAxles, RailAdhesion.Profile adhesion) {
    }

    private VehiclePhysicsGroups() {
    }

    public static List<Vehicle> vehicles(List<VehiclePhysicsEntry> entries) {
        List<Vehicle> vehicles = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        for (int i = 0; i < entries.size();) {
            VehiclePhysicsEntry entry = entries.get(i);
            VehiclePhysicsEntry.Group group = entry.group();
            if (group == null) {
                vehicles.add(new Vehicle(i, i + 1, entry.physics()));
                i++;
                continue;
            }
            if (group.index() != 0 || group.size() > entries.size() - i || !seen.add(group.id())) {
                throw new IllegalArgumentException("Invalid vehicle group sequence");
            }
            int axleCount = 0;
            for (int part = 0; part < group.size(); part++) {
                VehiclePhysicsEntry next = entries.get(i + part);
                VehiclePhysicsEntry.Group member = next.group();
                if (member == null || !member.id().equals(group.id()) || member.index() != part
                        || member.size() != group.size() || !entry.physics().equals(next.physics())) {
                    throw new IllegalArgumentException("Inconsistent vehicle group");
                }
                axleCount += member.firstAxles() + member.secondAxles();
            }
            int totalAxles = axleCount;
            if (totalAxles > VehiclePhysics.MAX_AXLE_NUMBER
                    || entry.physics().drivenAxles().stream().anyMatch(axle -> axle > totalAxles)) {
                throw new IllegalArgumentException("Invalid grouped axle layout");
            }
            vehicles.add(new Vehicle(i, i + group.size(), entry.physics()));
            i += group.size();
        }
        return List.copyOf(vehicles);
    }

    public static List<VehiclePhysicsEntry> regroup(List<VehiclePhysicsEntry> entries, int first, int last,
            VehiclePhysics physics, int[] layout, UUID groupId) {
        if (first < 0 || last < first || last >= entries.size() || physics == null
                || layout.length != (last - first + 1) * 2) {
            throw new IllegalArgumentException("Invalid group");
        }
        int size = last - first + 1;
        List<VehiclePhysicsEntry> updated = new ArrayList<>(entries);
        for (Vehicle vehicle : vehicles(entries)) {
            if (vehicle.first() <= last && vehicle.end() > first) {
                for (int i = vehicle.first(); i < vehicle.end(); i++) {
                    updated.set(i, new VehiclePhysicsEntry(null, null));
                }
            }
        }
        for (int i = 0; i < size; i++) {
            VehiclePhysicsEntry.Group group = size > 1
                ? new VehiclePhysicsEntry.Group(groupId, i, size, layout[i * 2], layout[i * 2 + 1]) : null;
            updated.set(first + i, new VehiclePhysicsEntry(physics, group));
        }
        vehicles(updated);
        return List.copyOf(updated);
    }

    public static double drivenGrip(List<Grip> parts, Set<Integer> drivenAxles) {
        int offset = 0;
        double weighted = 0;
        for (Grip part : parts) {
            for (int axle : drivenAxles) {
                if (axle > offset && axle <= offset + part.firstAxles()) weighted += part.adhesion().first();
                else if (axle > offset + part.firstAxles()
                        && axle <= offset + part.firstAxles() + part.secondAxles()) weighted += part.adhesion().second();
            }
            offset += part.firstAxles() + part.secondAxles();
        }
        return weighted / drivenAxles.size();
    }

    public static double brakingGrip(List<Grip> parts) {
        int axles = 0;
        double weighted = 0;
        for (Grip part : parts) {
            weighted += part.firstAxles() * part.adhesion().first()
                + part.secondAxles() * part.adhesion().second();
            axles += part.firstAxles() + part.secondAxles();
        }
        return weighted / axles;
    }

    public static int slippingBogeys(Set<Integer> drivenAxles, int offset, int firstCount, int secondCount) {
        Set<Integer> local = new HashSet<>();
        for (int axle : drivenAxles) if (axle > offset) local.add(axle - offset);
        return BogeyAxleLayout.slippingBogeys(local, firstCount, secondCount);
    }
}
