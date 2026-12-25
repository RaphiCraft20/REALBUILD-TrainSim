package de.raphi.create_trainsim.controller;

import de.raphi.create_trainsim.physics.VehiclePhysics;
import de.raphi.create_trainsim.physics.BrakeDynamics;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;

public final class TrainControllerState {
    public enum Type { COMBINED_LEVER, SEPARATE_LEVERS, NOTCHED_THROTTLE }
    public enum Direction { NEUTRAL, FORWARD, BACKWARD }
    public enum NotchMode { INTEGER, DECIMAL }
    public enum BrakeMode { SERVICE, FAST, MAGNETIC }
    public enum Command {
        REVERSER_FORWARD, REVERSER_BACKWARD, THROTTLE_UP, THROTTLE_DOWN,
        THROTTLE_FULL, THROTTLE_ZERO, BRAKE_APPLY, BRAKE_RELEASE, EMERGENCY_BRAKE,
        PARKING_BRAKE_APPLY, PARKING_BRAKE_RELEASE, AFB_SPEED_UP, AFB_SPEED_DOWN, AFB_TOGGLE,
        BRAKE_POSITION_G, BRAKE_POSITION_P, BRAKE_POSITION_R
    }
    public enum Rejection {
        NONE, MAIN_SWITCH_OFF, REVERSER_NEUTRAL, BRAKE_APPLIED, TRACTION_LOCKED, TRAIN_MOVING,
        PARKING_BRAKE_APPLIED, AFB_UNAVAILABLE, AFB_ACTIVE, BRAKE_POSITION_MOVING, BRAKE_POSITION_UNAVAILABLE
    }

    public static final double STEP = 0.1;
    public static final double FAST_BRAKE = 1.5;
    public static final double MAGNETIC_BRAKE = 2.0;
    public static final double THROTTLE_STEP = 0.1;
    public static final double MIN_ACCELERATION = 0.01;
    public static final double MAX_ACCELERATION = 3.0;
    public static final double MIN_BRAKE_DECELERATION = 0.01;
    public static final double MAX_BRAKE_DECELERATION = 3.0;
    public static final int MAX_NOTCHES = 100;
    public static final int MAX_CONFIGURED_SPEED = 1000;
    public static final int MAX_AFB_SPEED = Integer.MAX_VALUE / 10 * 10;
    private Type type = Type.COMBINED_LEVER;
    private Direction direction = Direction.NEUTRAL;
    private NotchMode notchMode = NotchMode.INTEGER;
    private double maxAcceleration = 1.0;
    private double maxBrakeDeceleration = 1.0;
    private int maxSpeed;
    private int maxNotches = 10;
    private int notch;
    private double throttle;
    private double brake;
    private boolean tractionLocked;
    private boolean parkingBrake;
    private boolean afbFitted;
    private boolean afbEnabled;
    private int afbTargetSpeed;
    private boolean realbuildPhysics;
    private VehiclePhysics.BrakeMode brakePosition = VehiclePhysics.BrakeMode.P;
    private double brakePressure;
    private double brakeStartSpeed;

    public Type type() { return type; }
    public Direction direction() { return direction; }
    public NotchMode notchMode() { return notchMode; }
    public double maxAcceleration() { return maxAcceleration; }
    public double maxBrakeDeceleration() { return maxBrakeDeceleration; }
    public int maxSpeed() { return maxSpeed; }
    public int maxNotches() { return maxNotches; }
    public int notch() { return notch; }
    public double throttle() { return type == Type.NOTCHED_THROTTLE ? (double) notch / maxNotches : throttle; }
    public double brake() { return brake; }
    public BrakeMode brakeMode() {
        return brake == MAGNETIC_BRAKE ? BrakeMode.MAGNETIC
            : brake == FAST_BRAKE ? BrakeMode.FAST : BrakeMode.SERVICE;
    }
    public boolean tractionLocked() { return tractionLocked; }
    public boolean parkingBrake() { return parkingBrake; }
    public boolean afbFitted() { return afbFitted; }
    public boolean afbAvailable() { return afbFitted && type != Type.NOTCHED_THROTTLE; }
    public boolean afbEnabled() { return afbEnabled && afbAvailable(); }
    public int afbTargetSpeed() { return afbTargetSpeed; }
    public boolean realbuildPhysics() { return realbuildPhysics; }
    public VehiclePhysics.BrakeMode brakePosition() { return brakePosition; }
    public double brakePressure() { return brakePressure; }
    public double brakeStartSpeed() { return brakeStartSpeed; }
    public void configureRealbuildPhysics(boolean enabled) { realbuildPhysics = enabled; }
    public double effectiveBrake() { return parkingBrake ? Math.max(1, brake) : brake; }
    public double combinedLever() { return throttle - brake; }

    public static VehiclePhysics.BrakeMode brakePositionFor(Command command) {
        return switch (command) {
            case BRAKE_POSITION_G -> VehiclePhysics.BrakeMode.G;
            case BRAKE_POSITION_P -> VehiclePhysics.BrakeMode.P;
            case BRAKE_POSITION_R -> VehiclePhysics.BrakeMode.R;
            default -> null;
        };
    }

    public static Rejection brakePositionRejection(boolean moving, boolean physical, double brakeWeight) {
        if (moving) return Rejection.BRAKE_POSITION_MOVING;
        if (!physical || brakeWeight <= 0) return Rejection.BRAKE_POSITION_UNAVAILABLE;
        return Rejection.NONE;
    }

    public void tickBrakePressure(double speed) {
        double target = Math.min(1, brake);
        if (brakePressure == 0 && target > 0) brakeStartSpeed = Math.abs(speed) * 72;
        double seconds = target > brakePressure
            ? BrakeDynamics.applicationSeconds(brakePosition) : BrakeDynamics.releaseSeconds(brakePosition);
        double step = 1 / (seconds * 20);
        brakePressure += Math.max(-step, Math.min(step, target - brakePressure));
        if (brakePressure < 1e-10) brakePressure = 0;
    }

    public void configure(Type type, double maxAcceleration, NotchMode notchMode, int maxNotches) {
        configure(type, maxAcceleration, maxBrakeDeceleration, notchMode, maxNotches);
    }

    public void configure(Type type, double maxAcceleration, double maxBrakeDeceleration,
            NotchMode notchMode, int maxNotches) {
        if (type == null || notchMode == null || !Double.isFinite(maxAcceleration)
                || maxAcceleration < MIN_ACCELERATION || maxAcceleration > MAX_ACCELERATION
                || !Double.isFinite(maxBrakeDeceleration) || maxBrakeDeceleration < MIN_BRAKE_DECELERATION
                || maxBrakeDeceleration > MAX_BRAKE_DECELERATION
                || maxNotches < 1 || maxNotches > MAX_NOTCHES) {
            throw new IllegalArgumentException("Invalid train controller configuration");
        }
        if (this.type != type) {
            throttle = 0;
            notch = 0;
            tractionLocked = brake > 0;
        }
        this.type = type;
        if (type == Type.NOTCHED_THROTTLE) afbEnabled = false;
        this.maxAcceleration = maxAcceleration;
        this.maxBrakeDeceleration = maxBrakeDeceleration;
        this.notchMode = notchMode;
        this.maxNotches = maxNotches;
        notch = Math.min(notch, maxNotches);
    }

    public void configureAfb(boolean fitted) {
        afbFitted = fitted;
        if (!afbAvailable()) afbEnabled = false;
    }

    public void configureMaxSpeed(int kmh) {
        if (kmh < 0 || kmh > MAX_CONFIGURED_SPEED) {
            throw new IllegalArgumentException("Invalid train maximum speed");
        }
        maxSpeed = kmh;
    }

    public double limitSpeed(double speed) {
        return maxSpeed == 0 ? speed : Math.copySign(Math.min(Math.abs(speed), maxSpeed / 72.0), speed);
    }

    public void mainSwitchOff() {
        throttle = 0;
        notch = 0;
        if (brake == 0) {
            tractionLocked = false;
        }
    }

    public Rejection apply(Command command, boolean mainSwitchOn, boolean moving) {
        switch (command) {
            case REVERSER_FORWARD -> {
                Direction next = direction == Direction.BACKWARD ? Direction.NEUTRAL : Direction.FORWARD;
                if (moving && next != direction) return Rejection.TRAIN_MOVING;
                if (!moving) direction = next;
            }
            case REVERSER_BACKWARD -> {
                Direction next = direction == Direction.FORWARD ? Direction.NEUTRAL : Direction.BACKWARD;
                if (moving && next != direction) return Rejection.TRAIN_MOVING;
                if (!moving) direction = next;
            }
            case THROTTLE_UP -> { return increaseThrottle(mainSwitchOn, false); }
            case THROTTLE_FULL -> { return increaseThrottle(mainSwitchOn, true); }
            case THROTTLE_DOWN -> {
                if (type == Type.COMBINED_LEVER && throttle == 0) {
                    applyBrake(false);
                } else {
                    decreaseThrottle(false);
                }
            }
            case THROTTLE_ZERO -> decreaseThrottle(true);
            case BRAKE_APPLY -> applyBrake(false);
            case EMERGENCY_BRAKE -> applyBrake(true);
            case PARKING_BRAKE_APPLY -> {
                parkingBrake = true;
                throttle = 0;
                notch = 0;
            }
            case PARKING_BRAKE_RELEASE -> {
                parkingBrake = false;
                unlockIfSafe();
            }
            case AFB_TOGGLE -> {
                if (!afbAvailable()) return Rejection.AFB_UNAVAILABLE;
                afbEnabled = !afbEnabled;
                throttle = 0;
                notch = 0;
            }
            case AFB_SPEED_UP -> {
                if (!afbAvailable()) return Rejection.AFB_UNAVAILABLE;
                afbTargetSpeed = (int) Math.min((long) MAX_AFB_SPEED, (long) afbTargetSpeed + 10);
            }
            case AFB_SPEED_DOWN -> {
                if (!afbAvailable()) return Rejection.AFB_UNAVAILABLE;
                afbTargetSpeed = Math.max(0, afbTargetSpeed - 10);
            }
            case BRAKE_RELEASE -> {
                brake = releaseBrake(brake);
                unlockIfSafe();
            }
            case BRAKE_POSITION_G, BRAKE_POSITION_P, BRAKE_POSITION_R -> {
                if (moving) return Rejection.BRAKE_POSITION_MOVING;
                brakePosition = brakePositionFor(command);
            }
        }
        return Rejection.NONE;
    }

    private Rejection increaseThrottle(boolean switchOn, boolean full) {
        if (full && type == Type.NOTCHED_THROTTLE) return Rejection.NONE;
        if (type == Type.COMBINED_LEVER && brake > 0) {
            brake = full ? 0 : releaseBrake(brake);
            unlockIfSafe();
            if (!full) return Rejection.NONE;
        }
        if (afbEnabled()) return Rejection.AFB_ACTIVE;
        if (!switchOn) return Rejection.MAIN_SWITCH_OFF;
        if (parkingBrake) return Rejection.PARKING_BRAKE_APPLIED;
        if (direction == Direction.NEUTRAL) return Rejection.REVERSER_NEUTRAL;
        if (brake > 0) return Rejection.BRAKE_APPLIED;
        if (realbuildPhysics && brakePressure > 0) return Rejection.BRAKE_APPLIED;
        if (tractionLocked) return Rejection.TRACTION_LOCKED;
        if (type == Type.NOTCHED_THROTTLE) {
            notch = Math.min(maxNotches, notch + 1);
        } else {
            throttle = full ? 1 : rounded(Math.min(1, throttle + THROTTLE_STEP));
        }
        return Rejection.NONE;
    }

    private void decreaseThrottle(boolean zero) {
        if (type == Type.NOTCHED_THROTTLE) {
            notch = zero ? 0 : Math.max(0, notch - 1);
        } else {
            throttle = zero ? 0 : rounded(Math.max(0, throttle - THROTTLE_STEP));
        }
        unlockIfSafe();
    }

    private void applyBrake(boolean fullService) {
        if (type == Type.COMBINED_LEVER) {
            if (fullService) {
                throttle = 0;
                brake = 1;
            } else if (throttle > 0) {
                throttle = rounded(Math.max(0, throttle - THROTTLE_STEP));
            } else {
                brake = advanceBrake(brake);
            }
        } else {
            brake = fullService ? 1 : advanceBrake(brake);
            tractionLocked = true;
        }
    }

    private static double advanceBrake(double position) {
        if (position >= FAST_BRAKE) return MAGNETIC_BRAKE;
        if (position >= 1) return FAST_BRAKE;
        return rounded(Math.min(1, position + STEP));
    }

    private static double releaseBrake(double position) {
        if (position > FAST_BRAKE) return FAST_BRAKE;
        if (position > 1) return 1;
        return rounded(Math.max(0, position - STEP));
    }

    private void unlockIfSafe() {
        if (brake == 0 && throttle() == 0) tractionLocked = false;
    }

    public NbtCompound writeConfigurationNbt() {
        NbtCompound nbt = new NbtCompound();
        nbt.putString("Type", type.name());
        nbt.putString("NotchMode", notchMode.name());
        nbt.putDouble("MaxAcceleration", maxAcceleration);
        nbt.putDouble("MaxBrakeDeceleration", maxBrakeDeceleration);
        nbt.putInt("MaxSpeed", maxSpeed);
        nbt.putInt("MaxNotches", maxNotches);
        nbt.putBoolean("AfbFitted", afbFitted);
        nbt.putBoolean("RealbuildPhysics", realbuildPhysics);
        return nbt;
    }

    public NbtCompound writeNbt() {
        NbtCompound nbt = writeConfigurationNbt();
        nbt.putString("Direction", direction.name());
        nbt.putInt("Notch", notch);
        nbt.putDouble("Throttle", throttle);
        nbt.putDouble("Brake", brake);
        nbt.putBoolean("TractionLocked", tractionLocked);
        nbt.putBoolean("ParkingBrake", parkingBrake);
        nbt.putBoolean("AfbEnabled", afbEnabled());
        nbt.putInt("AfbTargetSpeed", afbTargetSpeed);
        nbt.putString("BrakePosition", brakePosition.name());
        nbt.putDouble("BrakePressure", brakePressure);
        nbt.putDouble("BrakeStartSpeed", brakeStartSpeed);
        return nbt;
    }

    public void readNbt(NbtCompound nbt) {
        type = enumValue(Type.class, nbt.getString("Type"), Type.COMBINED_LEVER);
        direction = enumValue(Direction.class, nbt.getString("Direction"), Direction.NEUTRAL);
        notchMode = enumValue(NotchMode.class, nbt.getString("NotchMode"), NotchMode.INTEGER);
        double acceleration = nbt.getDouble("MaxAcceleration");
        maxAcceleration = Double.isFinite(acceleration) && acceleration >= MIN_ACCELERATION
            && acceleration <= MAX_ACCELERATION ? acceleration : 1.0;
        double braking = nbt.getDouble("MaxBrakeDeceleration");
        maxBrakeDeceleration = nbt.contains("MaxBrakeDeceleration", NbtElement.NUMBER_TYPE)
            && Double.isFinite(braking) && braking >= MIN_BRAKE_DECELERATION
            && braking <= MAX_BRAKE_DECELERATION ? braking : maxAcceleration;
        int speed = nbt.getInt("MaxSpeed");
        maxSpeed = speed >= 0 && speed <= MAX_CONFIGURED_SPEED ? speed : 0;
        int count = nbt.getInt("MaxNotches");
        maxNotches = count >= 1 && count <= MAX_NOTCHES ? count : 10;
        notch = Math.max(0, Math.min(maxNotches, nbt.getInt("Notch")));
        throttle = validPosition(nbt.getDouble("Throttle"));
        double savedBrake = nbt.getDouble("Brake");
        brake = savedBrake == FAST_BRAKE || savedBrake == MAGNETIC_BRAKE
            ? savedBrake : !Double.isFinite(savedBrake) || savedBrake > 1 ? 1 : validPosition(savedBrake);
        tractionLocked = nbt.contains("TractionLocked", NbtElement.BYTE_TYPE)
            && nbt.getBoolean("TractionLocked");
        parkingBrake = nbt.getBoolean("ParkingBrake");
        afbFitted = nbt.getBoolean("AfbFitted");
        afbEnabled = nbt.getBoolean("AfbEnabled") && afbAvailable();
        realbuildPhysics = nbt.getBoolean("RealbuildPhysics");
        brakePosition = enumValue(VehiclePhysics.BrakeMode.class, nbt.getString("BrakePosition"),
            VehiclePhysics.BrakeMode.P);
        brakePressure = validPosition(nbt.getDouble("BrakePressure"));
        double startSpeed = nbt.getDouble("BrakeStartSpeed");
        brakeStartSpeed = Double.isFinite(startSpeed) && startSpeed >= 0 ? startSpeed : 0;
        int target = nbt.getInt("AfbTargetSpeed");
        afbTargetSpeed = target >= 0 && target <= MAX_AFB_SPEED && target % 10 == 0 ? target : 0;
        if (afbEnabled) {
            throttle = 0;
            notch = 0;
        }
        if (parkingBrake) {
            throttle = 0;
            notch = 0;
        }
        if (type == Type.COMBINED_LEVER) {
            if (brake > 0) throttle = 0;
            tractionLocked = false;
        } else if (brake > 0) {
            tractionLocked = true;
        }
    }

    private static double validPosition(double value) {
        return Double.isFinite(value) && value >= 0 && value <= 1 ? value : 0;
    }

    private static double rounded(double value) {
        return Math.round(value * 1000) / 1000.0;
    }

    private static <T extends Enum<T>> T enumValue(Class<T> type, String value, T fallback) {
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException exception) {
            return fallback;
        }
    }
}
