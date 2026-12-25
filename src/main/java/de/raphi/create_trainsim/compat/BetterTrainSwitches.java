package de.raphi.create_trainsim.compat;

import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.entity.TravellingPoint.ITrackSelector;
import com.simibubi.create.content.trains.station.GlobalStation;
import java.lang.reflect.Method;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;

public final class BetterTrainSwitches {
    private record RouteApi(Method driving, Method approach, Method scout) {}

    private static final RouteApi API = load();

    private BetterTrainSwitches() {}

    private static RouteApi load() {
        if (!FabricLoader.getInstance().isModLoaded("bettertrainswitches")) return null;
        try {
            Class<?> route = Class.forName("de.ultrabuildmc.bettertrainswitches.route.RouteAssist");
            return new RouteApi(route.getMethod("isDriving", Train.class),
                route.getMethod("mayApproach", Train.class, GlobalStation.class),
                route.getMethod("scoutSelector", Train.class, boolean.class, ITrackSelector.class));
        } catch (ReflectiveOperationException e) {
            LoggerFactory.getLogger("create_trainsim").error(
                "Unsupported BetterTrainSwitches route API; station stopping zones disabled", e);
            return null;
        }
    }

    public static boolean driving(Train train) {
        return API != null && (boolean) call(API.driving, train);
    }

    public static boolean mayApproach(Train train, GlobalStation station) {
        return (boolean) call(API.approach, train, station);
    }

    public static ITrackSelector scout(Train train, boolean backwards, ITrackSelector fallback) {
        return (ITrackSelector) call(API.scout, train, backwards, fallback);
    }

    private static Object call(Method method, Object... arguments) {
        try {
            return method.invoke(null, arguments);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("BetterTrainSwitches route call failed: " + method, e);
        }
    }
}
