package de.raphi.create_trainsim.controller;

import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

public final class ControllerKeyRepeat {
    private static final int INITIAL_DELAY_TICKS = 8;
    private static final int REPEAT_INTERVAL_TICKS = 3;
    private static final int REMEMBERED_REJECTIONS = 64;

    public record Action(TrainControllerState.Command command, long pressId) {}

    private final Map<TrainControllerState.Command, HeldKey> held =
        new EnumMap<>(TrainControllerState.Command.class);
    private final Set<Long> rejected = new LinkedHashSet<>();
    private long nextPressId;

    public Action update(TrainControllerState.Command key, boolean pressed, TrainControllerState.Command command) {
        if (!pressed) {
            held.remove(key);
            return null;
        }
        HeldKey current = held.get(key);
        if (current == null) {
            current = new HeldKey(command, ++nextPressId);
            held.put(key, current);
            return new Action(current.command, current.pressId);
        }
        current.ticks++;
        if (!current.blocked && repeatable(current.command) && current.ticks >= INITIAL_DELAY_TICKS
                && (current.ticks - INITIAL_DELAY_TICKS) % REPEAT_INTERVAL_TICKS == 0) {
            return new Action(current.command, current.pressId);
        }
        return null;
    }

    public boolean reject(long pressId) {
        for (HeldKey current : held.values()) {
            if (current.pressId == pressId) current.blocked = true;
        }
        if (!rejected.add(pressId)) return false;
        if (rejected.size() > REMEMBERED_REJECTIONS) rejected.remove(rejected.iterator().next());
        return true;
    }

    public void clear() {
        held.clear();
    }

    private static boolean repeatable(TrainControllerState.Command command) {
        return command == TrainControllerState.Command.THROTTLE_UP
            || command == TrainControllerState.Command.THROTTLE_DOWN
            || command == TrainControllerState.Command.BRAKE_APPLY
            || command == TrainControllerState.Command.BRAKE_RELEASE
            || command == TrainControllerState.Command.AFB_SPEED_UP
            || command == TrainControllerState.Command.AFB_SPEED_DOWN;
    }

    private static final class HeldKey {
        final TrainControllerState.Command command;
        final long pressId;
        int ticks;
        boolean blocked;

        HeldKey(TrainControllerState.Command command, long pressId) {
            this.command = command;
            this.pressId = pressId;
        }
    }
}
