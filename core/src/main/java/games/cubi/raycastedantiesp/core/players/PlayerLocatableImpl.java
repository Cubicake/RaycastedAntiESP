package games.cubi.raycastedantiesp.core.players;

import games.cubi.locatables.api.FloatingLocatableEquality;
import games.cubi.utils.VarHandler;

import java.lang.invoke.VarHandle;
import java.util.Objects;
import java.util.UUID;

/** The location source owns writes. Packet and engine readers can observe fields from adjacent updates. */
public final class PlayerLocatableImpl implements PlayerLocatable, FloatingLocatableEquality {
    private volatile UUID world; private static final VarHandle WORLD = VarHandler.get(PlayerLocatableImpl.class, "world", UUID.class);
    private volatile double x; private static final VarHandle X = VarHandler.get(PlayerLocatableImpl.class, "x", double.class);
    private volatile double y; private static final VarHandle Y = VarHandler.get(PlayerLocatableImpl.class, "y", double.class);
    private volatile double z; private static final VarHandle Z = VarHandler.get(PlayerLocatableImpl.class, "z", double.class);
    private volatile float yaw; private static final VarHandle YAW = VarHandler.get(PlayerLocatableImpl.class, "yaw", float.class);
    private volatile float pitch; private static final VarHandle PITCH = VarHandler.get(PlayerLocatableImpl.class, "pitch", float.class);
    private volatile PlayerPose pose; private static final VarHandle POSE = VarHandler.get(PlayerLocatableImpl.class, "pose", PlayerPose.class);
    private volatile float cameraYOffset; private static final VarHandle CAMERA_Y_OFFSET = VarHandler.get(PlayerLocatableImpl.class, "cameraYOffset", float.class);

    public PlayerLocatableImpl() {
        POSE.setOpaque(this, PlayerPose.UNKNOWN);
    }

    public void update(UUID world, double x, double y, double z, float yaw, float pitch, PlayerPose pose, float cameraYOffset) {
        Objects.requireNonNull(world);
        Objects.requireNonNull(pose);
        YAW.setOpaque(this, yaw);
        PITCH.setOpaque(this, pitch);
        POSE.setOpaque(this, pose);
        CAMERA_Y_OFFSET.setOpaque(this, cameraYOffset);
        setLocation(world, x, y, z);
    }

    @Override
    public UUID world() {
        return (UUID) WORLD.getOpaque(this);
    }

    @Override
    public double x() {
        return (double) X.getOpaque(this);
    }

    @Override
    public double y() {
        return (double) Y.getOpaque(this);
    }

    @Override
    public double z() {
        return (double) Z.getOpaque(this);
    }

    @Override
    public float yaw() {
        return (float) YAW.getOpaque(this);
    }

    @Override
    public float pitch() {
        return (float) PITCH.getOpaque(this);
    }

    @Override
    public PlayerPose pose() {
        return (PlayerPose) POSE.getOpaque(this);
    }

    @Override
    public float cameraYOffset() {
        return (float) CAMERA_Y_OFFSET.getOpaque(this);
    }

    @Override
    public PlayerLocatableImpl setX(double x) {
        X.setOpaque(this, x);
        return this;
    }

    @Override
    public PlayerLocatableImpl setY(double y) {
        Y.setOpaque(this, y);
        return this;
    }

    @Override
    public PlayerLocatableImpl setZ(double z) {
        Z.setOpaque(this, z);
        return this;
    }

    @Override
    public PlayerLocatableImpl setPosition(double x, double y, double z) {
        X.setOpaque(this, x);
        Y.setOpaque(this, y);
        Z.setOpaque(this, z);
        return this;
    }

    @Override
    public PlayerLocatableImpl setWorld(UUID world) {
        WORLD.setOpaque(this, world);
        return this;
    }

    @Override
    public PlayerLocatableImpl setLocation(UUID world, double x, double y, double z) {
        setPosition(x, y, z);
        return setWorld(world);
    }

    @Override
    public LocatableType getType() {
        return LocatableType.ThreadSafe;
    }

    @Override
    public boolean equals(Object other) {
        return isEqualTo(other);
    }

    @Override
    public int hashCode() {
        return makeHash();
    }

    @Override
    public boolean strictlyEquals(Object other) {
        return other instanceof PlayerLocatableImpl && equals(other);
    }

    @Override
    public String toString() {
        return getType() +
                "{" +
                "world=" + world() +
                ", x=" + x() +
                ", y=" + y() +
                ", z=" + z() +
                ", pose=" + pose() +
                ", pitch=" + pitch() +
                ", yaw=" + yaw() +
                '}';
    }
}
