package de.raphi.create_trainsim.physics;

import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageBogey;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.bogey.BogeySizes;
import de.raphi.create_trainsim.mainswitch.TrainStateManager;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.EnumMap;
import java.util.OptionalDouble;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class TrainVehiclePhysics {
    private static final Logger LOGGER = LoggerFactory.getLogger("create_trainsim");
    private static final Set<String> UNKNOWN_BOGEYS = new HashSet<>();
    private static final Set<Train> INVALID_GROUPS =
        Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static final Set<Train> BRAKING_FALLBACK =
        Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    private TrainVehiclePhysics() {
    }

    public static Optional<ConsistPhysics> consist(Train train) {
        List<VehiclePhysics> vehicles = new ArrayList<>();
        try {
            for (VehiclePhysicsGroups.Vehicle vehicle : groups(train)) {
                if (vehicle.physics() == null) return Optional.empty();
                vehicles.add(vehicle.physics());
            }
        } catch (IllegalArgumentException exception) {
            if (INVALID_GROUPS.add(train)) LOGGER.warn("Invalid grouped vehicle physics for train {}", train.id, exception);
            return Optional.empty();
        }
        INVALID_GROUPS.remove(train);
        return vehicles.isEmpty() ? Optional.empty() : Optional.of(new ConsistPhysics(vehicles));
    }

    public static List<VehiclePhysicsEntry> entries(Train train) {
        List<VehiclePhysicsEntry> entries = new ArrayList<>();
        for (Carriage carriage : train.carriages) {
            VehiclePhysicsHolder holder = (VehiclePhysicsHolder) carriage;
            entries.add(new VehiclePhysicsEntry(holder.createTrainsim$getVehiclePhysics(),
                holder.createTrainsim$getVehicleGroup()));
        }
        return entries;
    }

    private static List<VehiclePhysicsGroups.Vehicle> groups(Train train) {
        List<VehiclePhysicsEntry> entries = entries(train);
        for (int i = 0; i < entries.size(); i++) {
            VehiclePhysicsEntry.Group group = entries.get(i).group();
            if (group != null && train.carriages.get(i).isOnTwoBogeys() != (group.secondAxles() > 0)) {
                throw new IllegalArgumentException("Vehicle group bogeys no longer match their layout");
            }
        }
        return VehiclePhysicsGroups.vehicles(entries);
    }

    public static Optional<ConsistPhysics> active(Train train) {
        return TrainStateManager.get(train).controller().realbuildPhysics() ? consist(train) : Optional.empty();
    }

    public static boolean observeWheelSlip(Train train, double throttle, double direction) {
        int signedDirection = (int) Math.signum(direction);
        if (throttle <= 0 || signedDirection == 0) return false;
        boolean slipping = false;
        for (VehiclePhysicsGroups.Vehicle vehicle : groups(train)) {
            if (vehicleTraction(train, vehicle, throttle).slipping()) {
                for (int i = vehicle.first(); i < vehicle.end(); i++) {
                    ((CarriageWheelSlip) train.carriages.get(i)).createTrainsim$observeSlip(signedDirection);
                }
                slipping = true;
            }
        }
        return slipping;
    }

    public static VehiclePhysics.Traction tractionWithSlip(Train train, double throttle) {
        double force = 0;
        boolean slipping = false;
        for (VehiclePhysicsGroups.Vehicle vehicle : groups(train)) {
            VehiclePhysics.Traction traction = vehicleTraction(train, vehicle, throttle);
            force += traction.forceKn();
            slipping |= traction.slipping();
        }
        return new VehiclePhysics.Traction(force, slipping);
    }

    private static VehiclePhysics.Traction vehicleTraction(Train train, VehiclePhysicsGroups.Vehicle vehicle,
            double throttle) {
        VehiclePhysics physics = vehicle.physics();
        if (physics == null) throw new IllegalStateException("Missing vehicle physics");
        if (!physics.powered() || physics.powerKw() == 0 || physics.drivenAxles().isEmpty() || throttle == 0) {
            return physics.tractionWithSlip(train.speed * 20, RailAdhesion.DRY, throttle);
        }
        if (vehicle.end() - vehicle.first() > 1) {
            return physics.tractionWithSlip(train.speed * 20,
                VehiclePhysicsGroups.drivenGrip(groupGrip(train, vehicle), physics.drivenAxles()), throttle);
        }
        Carriage carriage = train.carriages.get(vehicle.first());
        boolean twoBogeys = carriage.isOnTwoBogeys();
        int first = twoBogeys ? axleCount(carriage.leadingBogey()) : 0;
        int second = twoBogeys ? axleCount(carriage.trailingBogey()) : 0;
        double coefficient = ((CarriageAdhesion) carriage).createTrainsim$getAdhesion()
            .driven(physics.drivenAxles(), first, second, twoBogeys);
        return physics.tractionWithSlip(train.speed * 20, coefficient, throttle);
    }

    public static double braking(Train train, double application) {
        double weightedAdhesion = 0;
        double mass = 0;
        for (VehiclePhysicsGroups.Vehicle vehicle : groups(train)) {
            VehiclePhysics physics = vehicle.physics();
            if (physics == null) throw new IllegalStateException("Missing vehicle physics");
            double coefficient;
            if (vehicle.end() - vehicle.first() > 1) {
                coefficient = VehiclePhysicsGroups.brakingGrip(groupGrip(train, vehicle));
            } else {
                Carriage carriage = train.carriages.get(vehicle.first());
                boolean twoBogeys = carriage.isOnTwoBogeys();
                int first = twoBogeys ? axleCount(carriage.leadingBogey()) : 0;
                int second = twoBogeys ? axleCount(carriage.trailingBogey()) : 0;
                coefficient = ((CarriageAdhesion) carriage).createTrainsim$getAdhesion()
                    .braking(first, second, twoBogeys);
            }

            mass += physics.massTonnes();
            weightedAdhesion += physics.massTonnes() * coefficient;
        }
        if (mass == 0) throw new IllegalStateException("Train has no vehicle mass");
        return RailAdhesion.braking(application, weightedAdhesion / mass);
    }

    public static double modeledFullBraking(Train train, ConsistPhysics consist, double startKmh,
            VehiclePhysics.BrakeMode mode) {
        int axles = 0;
        int max = 0;
        boolean tied = false;
        boolean unknownAxles = false;
        VehiclePhysics.BrakeEquipment equipment = null;
        EnumMap<VehiclePhysics.BrakeEquipment, Integer> counts = new EnumMap<>(VehiclePhysics.BrakeEquipment.class);
        List<VehiclePhysicsGroups.Vehicle> vehicles = groups(train);
        for (VehiclePhysicsGroups.Vehicle vehicle : vehicles) {
            counts.merge(vehicle.physics().brakeEquipment(), 1, Integer::sum);
            for (int i = vehicle.first(); i < vehicle.end(); i++) {
                Carriage carriage = train.carriages.get(i);
                VehiclePhysicsEntry.Group group = ((VehiclePhysicsHolder) carriage).createTrainsim$getVehicleGroup();
                int first = group == null ? axleCount(carriage.leadingBogey()) : group.firstAxles();
                int second = group == null
                    ? (carriage.isOnTwoBogeys() ? axleCount(carriage.trailingBogey()) : 0) : group.secondAxles();
                if (first <= 0 || (carriage.isOnTwoBogeys() && second <= 0)) unknownAxles = true;
                else axles += first + second;
            }
        }
        for (var entry : counts.entrySet()) {
            if (entry.getValue() > max) {
                max = entry.getValue();
                equipment = entry.getKey();
                tied = false;
            } else if (entry.getValue() == max) tied = true;
        }
        double percentage = consist.brakePercentage(mode);
        OptionalDouble distance = equipment == null || tied || unknownAxles ? OptionalDouble.empty()
            : MindenerBraking.distance(startKmh, percentage, axles, mode, equipment,
                vehicles.size() == 1 && vehicles.get(0).physics().powered());
        if (distance.isPresent()) {
            BRAKING_FALLBACK.remove(train);
            return BrakeDynamics.fullDeceleration(startKmh / 3.6, distance.getAsDouble(),
                BrakeDynamics.applicationSeconds(mode));
        }
        if (BRAKING_FALLBACK.add(train)) {
            LOGGER.warn("Train {} uses provisional braking: Mindener model unavailable for mode {}, speed {} km/h, "
                + "brake percentage {}, axles {}, or mixed brake equipment", train.id, mode, startKmh, percentage, axles);
        }
        return 1.0;
    }

    private static List<VehiclePhysicsGroups.Grip> groupGrip(Train train, VehiclePhysicsGroups.Vehicle vehicle) {
        List<VehiclePhysicsGroups.Grip> parts = new ArrayList<>();
        for (int i = vehicle.first(); i < vehicle.end(); i++) {
            Carriage carriage = train.carriages.get(i);
            VehiclePhysicsEntry.Group part = ((VehiclePhysicsHolder) carriage).createTrainsim$getVehicleGroup();
            parts.add(new VehiclePhysicsGroups.Grip(part.firstAxles(), part.secondAxles(),
                ((CarriageAdhesion) carriage).createTrainsim$getAdhesion()));
        }
        return parts;
    }

    public static void updateWheelSlipAnimations(Train train, boolean active) {
        for (int i = 0; i < train.carriages.size(); i++) {
            Carriage carriage = train.carriages.get(i);
            int direction = ((CarriageWheelSlip) carriage).createTrainsim$takeSlipDirection();
            int animation = 0;
            VehiclePhysics physics = ((VehiclePhysicsHolder) carriage).createTrainsim$getVehiclePhysics();
            if (active && direction != 0 && physics != null && physics.powered()) {
                VehiclePhysicsEntry.Group group = ((VehiclePhysicsHolder) carriage).createTrainsim$getVehicleGroup();
                int firstCount = group == null ? axleCount(carriage.leadingBogey()) : group.firstAxles();
                int secondCount = group == null
                    ? (carriage.isOnTwoBogeys() ? axleCount(carriage.trailingBogey()) : 0) : group.secondAxles();
                int offset = 0;
                if (group != null) {
                    for (int previous = i - group.index(); previous < i; previous++) {
                        VehiclePhysicsEntry.Group part = ((VehiclePhysicsHolder) train.carriages.get(previous))
                            .createTrainsim$getVehicleGroup();
                        offset += part.firstAxles() + part.secondAxles();
                    }
                }
                animation = VehiclePhysicsGroups.slippingBogeys(physics.drivenAxles(), offset, firstCount, secondCount);
                if (animation != 0 && direction < 0) animation |= 4;
            }
            int value = animation;
            carriage.forEachPresentEntity(entity ->
                ((WheelSlipAnimation) entity).createTrainsim$setSlipAnimation(value));
        }
    }

    public static int axleCount(CarriageBogey bogey) {
        var style = bogey.getStyle();
        int count = BogeyAxleLayout.axleCount(style.id.getNamespace(), style.id.getPath(),
            style.cycleGroup.getPath(), bogey.getSize().equals(BogeySizes.LARGE));
        if (count == 0 && UNKNOWN_BOGEYS.add(style.id.toString())) {
            LOGGER.warn("Cannot determine axle layout for bogey style {}", style.id);
        }
        return count;
    }
}
