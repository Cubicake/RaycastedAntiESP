package games.cubi.raycastedantiesp.packetevents.viewcontrollers;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.entity.EntityPositionData;
import com.github.retrooper.packetevents.protocol.vector.positionpath.LinearPositionPath;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityHeadLook;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityPositionSync;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityVelocity;
import games.cubi.raycastedantiesp.core.tracked.NettyEntity;

import java.util.function.Consumer;

// Snapshot the packet fields, not the tracked state. A queued sync must preserve any
// velocity or head rotation applied by earlier packets when the entity finally spawns.
record PEPositionSync(Vector3d position, float yaw, float pitch, boolean onGround, Vector3d velocity, Float headYaw) {
    static PEPositionSync read(WrapperPlayServerEntityPositionSync packet) {
        ServerVersion version = packet.getServerVersion();
        if (version.isOlderThan(ServerVersion.V_26_3)) {
            EntityPositionData values = packet.getValues();
            return new PEPositionSync(values.getPosition(), values.getYaw(), values.getPitch(),
                    packet.isOnGround(), values.getDeltaMovement(), null);
        }
        // getValues() synthesizes zero velocity for 26.3+ and discards the 26.4 head rotation.
        return new PEPositionSync(packet.getPosition().getEndPosition(), packet.getYRot(), packet.getXRot(),
                packet.isOnGround(), null, version.isNewerThanOrEquals(ServerVersion.V_26_4) ? packet.getYHeadRot() : null);
    }

    void apply(NettyEntity<?> entity) {
        entity.setPosition(position.x, position.y, position.z);
        entity.setYaw(yaw).setPitch(pitch).setOnGround(onGround);
        if (velocity != null) {
            entity.setVelocity(velocity.x, velocity.y, velocity.z);
        }
        if (headYaw != null) {
            entity.setHeadYaw(headYaw);
        }
    }

    static void writeCorrection(Consumer<PacketWrapper<?>> writer, NettyEntity<?> entity, boolean sentSpawn) {
        ServerVersion version = PacketEvents.getAPI().getServerManager().getVersion();
        int id = entity.entityID();
        Vector3d position = new Vector3d(entity.x(), entity.y(), entity.z());
        if (version.isOlderThan(ServerVersion.V_26_3)) {
            EntityPositionData values = new EntityPositionData(position, velocityOf(entity), entity.yaw(), entity.pitch());
            writer.accept(new WrapperPlayServerEntityPositionSync(id, values, entity.onGround()));
        } else {
            writer.accept(new WrapperPlayServerEntityPositionSync(id, new LinearPositionPath(position),
                    entity.yaw(), entity.pitch(), entity.headYaw(), entity.onGround()));
            // A fresh spawn already carries velocity. A retained client entity needs an explicit update.
            if (!sentSpawn) {
                writer.accept(new WrapperPlayServerEntityVelocity(id, velocityOf(entity)));
            }
        }
        if (version.isOlderThan(ServerVersion.V_26_4)) {
            writer.accept(new WrapperPlayServerEntityHeadLook(id, entity.headYaw()));
        }
    }

    private static Vector3d velocityOf(NettyEntity<?> entity) {
        return new Vector3d(entity.velocityX(), entity.velocityY(), entity.velocityZ());
    }
}
