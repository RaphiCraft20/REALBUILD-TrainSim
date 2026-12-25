package de.raphi.create_trainsim.mainswitch;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import de.raphi.create_trainsim.controller.TrainControllerState;

public final class TrainState {
    private static final int WHEEL_SLIP_WARNING_TICKS = 10;
    private boolean mainSwitchOn;
    private boolean manualTick;
    private boolean wheelSlip;
    private boolean observedWheelSlip;
    private int wheelSlipWarningTicks;
    private final TrainControllerState controller = new TrainControllerState();

    public TrainControllerState controller() {
        return controller;
    }

    public boolean isMainSwitchOn() {
        return mainSwitchOn;
    }

    public boolean wasManuallyControlled() {
        return manualTick;
    }

    public boolean wheelSlip() {
        return wheelSlip;
    }

    public void recordWheelSlip() {
        observedWheelSlip = true;
    }

    public boolean finishWheelSlipTick(boolean physicsActive) {
        boolean previous = wheelSlip;
        if (!physicsActive) {
            wheelSlip = false;
            wheelSlipWarningTicks = 0;
        } else if (observedWheelSlip) {
            wheelSlip = true;
            wheelSlipWarningTicks = WHEEL_SLIP_WARNING_TICKS;
        } else if (wheelSlipWarningTicks > 0 && --wheelSlipWarningTicks == 0) {
            wheelSlip = false;
        }
        observedWheelSlip = false;
        return previous != wheelSlip;
    }

    public void setManuallyControlled(boolean manualTick) {
        this.manualTick = manualTick;
    }

    public void setMainSwitchOn(boolean enabled) {
        mainSwitchOn = enabled;
        if (!enabled) controller.mainSwitchOff();
    }

    public NbtCompound writeNbt() {
        NbtCompound nbt = new NbtCompound();
        nbt.putBoolean("MainSwitchOn", mainSwitchOn);
        nbt.put("Controller", controller.writeNbt());
        return nbt;
    }

    public NbtCompound writeNetworkNbt() {
        NbtCompound nbt = writeNbt();
        nbt.putBoolean("WheelSlip", wheelSlip);
        return nbt;
    }

    public void readNetworkNbt(NbtCompound nbt) {
        readNbt(nbt);
        wheelSlip = nbt.getBoolean("WheelSlip");
    }

    public void readNbt(NbtCompound nbt) {
        wheelSlip = false;
        observedWheelSlip = false;
        wheelSlipWarningTicks = 0;
        mainSwitchOn = nbt.getBoolean("MainSwitchOn");
        if (nbt.contains("Controller", NbtElement.COMPOUND_TYPE)) {
            controller.readNbt(nbt.getCompound("Controller"));
        }
        if (!mainSwitchOn) controller.mainSwitchOff();
    }
}
