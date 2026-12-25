package incursion;

import net.minecraft.nbt.*;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import java.io.*;
import java.nio.file.*;
import java.util.zip.InflaterInputStream;

/** Lee (sin modificar) la superficie del Overworld de otro mundo, alrededor de 0,0. */
public final class WorldReader {
    public static final int SIZE = 128, STEP = 4; // 128 celdas de 4 bloques = 512 bloques
    public final int[] heights = new int[SIZE * SIZE];
    public final int[] colors = new int[SIZE * SIZE];
    public int chunks;

    public static WorldReader read(Path world) throws IOException {
        WorldReader out = new WorldReader();
        for (int cz = -16; cz < 16; cz++)
            for (int cx = -16; cx < 16; cx++) {
                NbtCompound chunk = chunk(world, cx, cz);
                if (chunk != null) out.sample(chunk, cx, cz);
            }
        return out;
    }

    private static NbtCompound chunk(Path world, int cx, int cz) throws IOException {
        Path file = world.resolve("region/r." + (cx >> 5) + "." + (cz >> 5) + ".mca");
        if (!Files.exists(file)) return null;
        try (RandomAccessFile f = new RandomAccessFile(file.toFile(), "r")) {
            if (f.length() < 8192) return null;
            f.seek(4L * ((cx & 31) + (cz & 31) * 32));
            int location = f.readInt();
            if (location == 0) return null;
            f.seek((location >>> 8) * 4096L);
            int length = f.readInt();
            if (f.readByte() != 2 || length <= 1) return null; // solo zlib, el formato por defecto
            byte[] data = new byte[length - 1];
            f.readFully(data);
            try (DataInputStream in = new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(data)))) {
                return NbtIo.readCompound(in);
            }
        }
    }

    private void sample(NbtCompound chunk, int cx, int cz) {
        long[] map = chunk.getCompound("Heightmaps").getLongArray("WORLD_SURFACE");
        if (map.length == 0) return;
        chunks++;
        NbtList sections = chunk.getList("sections", NbtElement.COMPOUND_TYPE);
        for (int z = 0; z < 16; z += STEP)
            for (int x = 0; x < 16; x += STEP) {
                int column = z * 16 + x;
                int value = (int) ((map[column / 7] >>> (column % 7 * 9)) & 511);
                if (value == 0) continue;
                int y = -64 + value - 1;
                int cell = ((cz + 16) * 4 + z / STEP) * SIZE + (cx + 16) * 4 + x / STEP;
                heights[cell] = y;
                colors[cell] = color(sections, x, y, z);
            }
    }

    private static int color(NbtList sections, int x, int y, int z) {
        for (int i = 0; i < sections.size(); i++) {
            NbtCompound section = sections.getCompound(i);
            if (section.getByte("Y") != (y >> 4)) continue;
            NbtCompound states = section.getCompound("block_states");
            NbtList palette = states.getList("palette", NbtElement.COMPOUND_TYPE);
            if (palette.isEmpty()) break;
            int index = 0;
            long[] data = states.getLongArray("data");
            if (data.length > 0) {
                int bits = Math.max(4, 32 - Integer.numberOfLeadingZeros(palette.size() - 1));
                int perLong = 64 / bits;
                int pos = ((y & 15) << 8) | (z << 4) | x;
                index = (int) ((data[pos / perLong] >>> (pos % perLong * bits)) & ((1L << bits) - 1));
            }
            Identifier id = Identifier.tryParse(palette.getCompound(index).getString("Name"));
            int c = id == null ? 0 : Registries.BLOCK.get(id).getDefaultMapColor().color;
            return c == 0 ? 0x808080 : c;
        }
        return 0x808080;
    }
}
