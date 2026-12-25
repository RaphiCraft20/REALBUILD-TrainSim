package de.raphi.create_trainsim;

import de.raphi.create_trainsim.mainswitch.GrenzzeichenCabSupport;
import de.raphi.create_trainsim.mainswitch.MainSwitchNetworking;
import de.raphi.create_trainsim.controller.TrainControlNetworking;
import de.raphi.create_trainsim.controller.StationTrainControlNetworking;
import de.raphi.create_trainsim.controller.StationApproach;
import de.raphi.create_trainsim.controller.TrainPhysicsConfig;
import de.raphi.create_trainsim.physics.VehiclePhysicsNetworking;
import de.raphi.create_trainsim.spawning.TrainSpawnNetworking;
import net.fabricmc.api.ModInitializer;

public class Create_trainsim implements ModInitializer {

    @Override
    public void onInitialize() {
        TrainPhysicsConfig.register();
        GrenzzeichenCabSupport.registerInteractionBehaviour();
        MainSwitchNetworking.register();
        TrainControlNetworking.register();
        StationTrainControlNetworking.register();
        StationApproach.register();
        VehiclePhysicsNetworking.register();
        TrainSpawnNetworking.register();
    }
}
