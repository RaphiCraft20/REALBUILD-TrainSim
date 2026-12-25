package de.raphi.create_trainsim.mixin;

import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.graph.DimensionPalette;
import com.simibubi.create.content.trains.graph.TrackGraph;
import de.raphi.create_trainsim.physics.VehiclePhysics;
import de.raphi.create_trainsim.physics.VehiclePhysicsHolder;
import de.raphi.create_trainsim.physics.VehiclePhysicsEntry;
import de.raphi.create_trainsim.physics.CarriageWheelSlip;
import de.raphi.create_trainsim.physics.CarriageAdhesion;
import de.raphi.create_trainsim.physics.RailAdhesion;
import de.raphi.create_trainsim.controller.TrainPhysicsConfig;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Carriage.class, remap = false)
public abstract class CarriageMixin implements VehiclePhysicsHolder, CarriageWheelSlip, CarriageAdhesion {
    @Unique private static final String CREATE_TRAINSIM_PHYSICS = "create_trainsim:vehicle_physics";
    @Unique private static final Logger CREATE_TRAINSIM_LOGGER = LoggerFactory.getLogger("create_trainsim");
    @Unique private VehiclePhysics createTrainsim$physics;
    @Unique private VehiclePhysicsEntry.Group createTrainsim$group;
    @Unique private int createTrainsim$slipDirection;
    @Unique private RailAdhesion.Profile createTrainsim$adhesion;

    @Override
    public RailAdhesion.Profile createTrainsim$getAdhesion() {
        if (createTrainsim$adhesion != null) return createTrainsim$adhesion;
        double dry = TrainPhysicsConfig.DRY_ADHESION.get();
        return new RailAdhesion.Profile(dry, dry);
    }

    @Override
    public void createTrainsim$setAdhesion(RailAdhesion.Profile profile) {
        createTrainsim$adhesion = profile;
    }

    @Override
    public void createTrainsim$observeSlip(int direction) {
        createTrainsim$slipDirection = direction;
    }

    @Override
    public int createTrainsim$takeSlipDirection() {
        int direction = createTrainsim$slipDirection;
        createTrainsim$slipDirection = 0;
        return direction;
    }

    @Override
    public VehiclePhysics createTrainsim$getVehiclePhysics() {
        return createTrainsim$physics;
    }

    @Override
    public void createTrainsim$setVehiclePhysics(VehiclePhysics physics) {
        createTrainsim$physics = physics;
    }

    @Override
    public VehiclePhysicsEntry.Group createTrainsim$getVehicleGroup() {
        return createTrainsim$group;
    }

    @Override
    public void createTrainsim$setVehicleGroup(VehiclePhysicsEntry.Group group) {
        createTrainsim$group = group;
    }

    @Inject(method = "write", at = @At("RETURN"))
    private void createTrainsim$writePhysics(DimensionPalette dimensions, CallbackInfoReturnable<NbtCompound> callback) {
        if (createTrainsim$physics != null) {
            callback.getReturnValue().put(CREATE_TRAINSIM_PHYSICS,
                new VehiclePhysicsEntry(createTrainsim$physics, createTrainsim$group).write());
        }
    }

    @Inject(method = "read", at = @At("RETURN"))
    private static void createTrainsim$readPhysics(NbtCompound nbt, TrackGraph graph, DimensionPalette dimensions,
            CallbackInfoReturnable<Carriage> callback) {
        if (!nbt.contains(CREATE_TRAINSIM_PHYSICS, NbtElement.COMPOUND_TYPE)) return;
        try {
            VehiclePhysicsEntry entry = VehiclePhysicsEntry.read(nbt.getCompound(CREATE_TRAINSIM_PHYSICS));
            VehiclePhysicsHolder holder = (VehiclePhysicsHolder) callback.getReturnValue();
            holder.createTrainsim$setVehiclePhysics(entry.physics());
            holder.createTrainsim$setVehicleGroup(entry.group());
        } catch (IllegalArgumentException exception) {
            CREATE_TRAINSIM_LOGGER.warn("Ignoring invalid saved vehicle physics", exception);
        }
    }
}
