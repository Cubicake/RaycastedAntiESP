package games.cubi.raycastedantiesp.packetevents.viewcontrollers;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.vector.positionpath.LinearPositionPath;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityHeadLook;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityPositionSync;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityVelocity;
import games.cubi.raycastedantiesp.packetevents.TestPacketEventsAPI;
import games.cubi.raycastedantiesp.packetevents.tracked.PacketEventsEntity;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PEPositionSyncTest {
    private static final Vector3d MOTION = new Vector3d(0.25, -0.5, 0.75);

    @Test
    void legacySyncCarriesVelocityAndNeedsHeadLook() {
        checkCorrections(ServerVersion.V_1_21_4, true, false);
        checkCorrections(ServerVersion.V_26_2, true, false);
    }

    @Test
    void pathSyncNeedsSeparateMotionAndHeadLook() {
        checkCorrections(ServerVersion.V_26_3, false, false);
    }

    @Test
    void pathSyncWithHeadYawNeedsOnlySeparateMotion() {
        checkCorrections(ServerVersion.V_26_4, false, true);
    }

    private void checkCorrections(ServerVersion version, boolean carriesMotion, boolean carriesHead) {
        var previous = PacketEvents.getAPI();
        var api = new TestPacketEventsAPI();
        api.setServerVersion(version);
        PacketEvents.setAPI(api);
        try {
            var source = new PacketEventsEntity(null, 1.25, 64, -3.5, 345, UUID.randomUUID(), false, 0, true);
            source.setVelocity(MOTION.x, MOTION.y, MOTION.z).setYaw(90).setPitch(-35).setHeadYaw(-135).setOnGround(true);
            for (boolean spawned : new boolean[]{false, true}) {
                List<PacketWrapper<?>> packets = new ArrayList<>();
                PEPositionSync.writeCorrection(packets::add, source, spawned);
                var sync = assertInstanceOf(WrapperPlayServerEntityPositionSync.class, packets.getFirst());
                assertEquals(version, sync.getServerVersion());
                PEPositionSync update = roundTrip(sync);
                var target = new PacketEventsEntity(null, 0, 0, 0, 345, UUID.randomUUID(), false, 0, true);
                target.setVelocity(1, 2, 3).setHeadYaw(45);
                update.apply(target);
                assertEquals(new Vector3d(1.25, 64, -3.5), new Vector3d(target.x(), target.y(), target.z()));
                assertEquals(90, target.yaw());
                assertEquals(-35, target.pitch());
                assertTrue(target.onGround());
                assertEquals(carriesHead ? -135 : 45, target.headYaw());
                assertEquals(carriesMotion ? MOTION : new Vector3d(1, 2, 3),
                        new Vector3d(target.velocityX(), target.velocityY(), target.velocityZ()));

                int index = 1;
                if (!spawned && !carriesMotion) {
                    var motion = assertInstanceOf(WrapperPlayServerEntityVelocity.class, packets.get(index++));
                    assertEquals(345, motion.getEntityId());
                    assertEquals(MOTION, motion.getVelocity());
                }
                if (!carriesHead) {
                    var head = assertInstanceOf(WrapperPlayServerEntityHeadLook.class, packets.get(index++));
                    assertEquals(345, head.getEntityId());
                    assertEquals(-135, head.getHeadYaw());
                }
                assertEquals(index, packets.size());
            }
        } finally {
            PacketEvents.setAPI(previous);
        }
    }

    private PEPositionSync roundTrip(WrapperPlayServerEntityPositionSync packet) {
        ByteBuf buffer = Unpooled.buffer();
        try {
            packet.setBuffer(buffer);
            packet.write();
            var decoded = new WrapperPlayServerEntityPositionSync(0, new LinearPositionPath(Vector3d.zero()), 0, 0, 0, false);
            decoded.setBuffer(buffer);
            decoded.read();
            assertFalse(buffer.isReadable());
            assertEquals(345, decoded.getId());
            return PEPositionSync.read(decoded);
        } finally {
            buffer.release();
        }
    }
}
