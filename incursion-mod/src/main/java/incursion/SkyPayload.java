package incursion;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** ticks == 0 significa cancelar. */
public record SkyPayload(int ticks, int centerX, int centerZ, int[] heights, int[] colors) implements CustomPayload {
    public static final Id<SkyPayload> ID = new Id<>(Identifier.of("incursion", "sky"));
    public static final PacketCodec<PacketByteBuf, SkyPayload> CODEC = PacketCodec.of(
        (p, b) -> {
            b.writeInt(p.ticks); b.writeInt(p.centerX); b.writeInt(p.centerZ);
            b.writeIntArray(p.heights); b.writeIntArray(p.colors);
        },
        b -> new SkyPayload(b.readInt(), b.readInt(), b.readInt(), b.readIntArray(), b.readIntArray()));

    @Override public Id<? extends CustomPayload> getId() { return ID; }
}
