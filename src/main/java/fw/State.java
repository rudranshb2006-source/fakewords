package fw;

import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;

public record State(UUID player, int words, boolean full, boolean talking) {
    static void write(State s, FriendlyByteBuf b) {
        b.writeUUID(s.player); b.writeVarInt(s.words); b.writeBoolean(s.full); b.writeBoolean(s.talking);
    }
    static State read(FriendlyByteBuf b) {
        return new State(b.readUUID(), b.readVarInt(), b.readBoolean(), b.readBoolean());
    }
}
