package de.raphi.create_trainsim.client;

import net.fabricmc.api.ClientModInitializer;
import de.raphi.create_trainsim.client.layers.KeybindingLayerManager;
import de.raphi.create_trainsim.client.notification.TrainNotificationConfig;
import de.raphi.create_trainsim.client.notification.TrainNotificationRenderer;
import de.raphi.create_trainsim.client.spawning.TrainSpawnClient;

public class Create_trainsimClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        TrainNotificationConfig.register();
        TrainNotificationRenderer.register();
        TrainControllerKeybinds.register();
        TrainCamera.register();
        MainSwitchClient.register();
        TrainControlClient.register();
        StationZoneRenderer.register();
        RealismTrainControlPanel.register();
        VehiclePhysicsScreen.register();
        KeybindingLayerManager.register();
        TrainSpawnClient.register();
    }
}
