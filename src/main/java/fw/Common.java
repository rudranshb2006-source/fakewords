package fw;

import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

@Mod("fakewords")
public class Common {
    static final SimpleChannel NET = NetworkRegistry.newSimpleChannel(new ResourceLocation("fakewords", "state"),
        () -> "1", NetworkRegistry.acceptMissingOr("1"), NetworkRegistry.acceptMissingOr("1"));

    public Common() {
        NET.registerMessage(0, State.class, State::write, State::read, Common::handle);
        if (FMLEnvironment.dist == Dist.CLIENT) Client.init(FMLJavaModLoadingContext.get().getModEventBus());
    }

    private static void handle(State s, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context ctx = supplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer from = ctx.getSender();
            if (from == null) { Client.receive(s); return; }
            // The LAN host passes each player's counter on to everyone else
            State out = new State(from.getUUID(), s.words(), s.full(), s.talking());
            for (ServerPlayer p : from.server.getPlayerList().getPlayers())
                if (p != from && NET.isRemotePresent(p.connection.connection))
                    NET.send(PacketDistributor.PLAYER.with(() -> p), out);
        });
        ctx.setPacketHandled(true);
    }
}
