package de.raphi.create_trainsim.physics;

public interface VehiclePhysicsHolder {
    VehiclePhysics createTrainsim$getVehiclePhysics();
    void createTrainsim$setVehiclePhysics(VehiclePhysics physics);
    VehiclePhysicsEntry.Group createTrainsim$getVehicleGroup();
    void createTrainsim$setVehicleGroup(VehiclePhysicsEntry.Group group);
}
