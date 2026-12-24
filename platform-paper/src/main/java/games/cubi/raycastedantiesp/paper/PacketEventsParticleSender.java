package games.cubi.raycastedantiesp.paper;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.netty.channel.ChannelHelper;
import com.github.retrooper.packetevents.protocol.particle.Particle;
import com.github.retrooper.packetevents.protocol.particle.data.ParticleDustData;
import com.github.retrooper.packetevents.protocol.particle.type.ParticleTypes;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerParticle;
import games.cubi.raycastedantiesp.core.players.PlayerData;
import games.cubi.raycastedantiesp.core.players.PlayerRegistry;
import games.cubi.raycastedantiesp.core.raycast.ParticleBatch;
import org.bukkit.entity.Player;

import java.util.UUID;
import java.util.concurrent.RejectedExecutionException;

final class PacketEventsParticleSender implements PaperParticleSpawner.Sender {
    private static final Particle<ParticleDustData> RED = dust(255, 0, 0);
    private static final Particle<ParticleDustData> GREEN = dust(0, 128, 0);
    private static final Particle<ParticleDustData> BLUE = dust(0, 0, 255);
    private static final Vector3f ZERO = new Vector3f(0, 0, 0);

    // Only the owning region submits. Netty releases the batch after its final read.
    private volatile boolean busy;

    private static Particle<ParticleDustData> dust(int red, int green, int blue) {
        return new Particle<>(ParticleTypes.DUST, new ParticleDustData(1f, red, green, blue));
    }

    @Override
    public boolean busy() {
        return busy;
    }

    @Override
    public void send(Player player, UUID world, ParticleBatch batch, long deadline) {
        PlayerData viewer = PlayerRegistry.get().getPlayerData(player.getUniqueId());
        if (viewer == null) return;
        int epoch = viewer.tryAcquireWorldEpochFor(world);
        if (epoch == PlayerData.INVALID_WORLD_EPOCH) return;
        User user = PacketEvents.getAPI().getPlayerManager().getUser(player);
        if (user == null) return;
        Object channel = user.getChannel();
        busy = true;
        try {
            ChannelHelper.runInEventLoop(channel, () -> {
                try {
                    if (System.nanoTime() - deadline >= 0 || !viewer.isConnected() || viewer.acquireWorldEpoch() != epoch || !ChannelHelper.isOpen(channel)) return;
                    writeBatch(user, batch);
                } finally {
                    busy = false;
                }
            });
        } catch (RejectedExecutionException ignored) {
            // The connection's event loop shut down before submission.
            busy = false;
        }
    }

    private static void writeBatch(User user, ParticleBatch batch) {
        WrapperPlayServerParticle packet = null;
        for (int i = 0; i < batch.size(); i++) {
            Particle<ParticleDustData> particle = switch (batch.colour(i)) {
                case RED -> RED;
                case GREEN -> GREEN;
                case BLUE -> BLUE;
            };
            Vector3d position = new Vector3d(batch.x(i), batch.y(i), batch.z(i));
            if (packet == null) {
                packet = new WrapperPlayServerParticle(particle, false, position, ZERO, 1, 0, false);
            } else {
                packet.setPosition(position);
                packet.setParticle(particle);
            }
            // PacketEvents serialises the wrapper synchronously. Normal writes preserve outgoing modifiers such as from CoordinateOffset.
            user.writePacket(packet);
        }
        user.flushPackets();
    }
}
