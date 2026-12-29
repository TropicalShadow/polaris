package club.tesseract.polar;

import club.tesseract.polar.region.RegionManager;
import net.hollowcube.polar.PolarChunk;
import net.hollowcube.polar.PolarSection;
import net.hollowcube.polar.PolarWorld;
import net.hollowcube.polar.PolarWriter;
import net.minestom.server.MinecraftServer;
import net.minestom.server.instance.Chunk;
import net.minestom.server.instance.block.Block;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Converts Minestom {@link Chunk} objects to Polar format for saving.
 *
 * <p>This serializer creates {@link PolarChunk} and {@link PolarSection} objects
 * from Minestom's internal chunk representation, suitable for writing to disk
 * via {@link PolarWriter}.
 */
public final class ChunkSerializer {

    private ChunkSerializer() {}

    /**
     * Serializes a RegionEntry (containing dirty chunks and the original world) to polar bytes.
     *
     * @param entry the region entry containing the PolarWorld and dirty chunks
     * @param regionSize the region size (chunks per side)
     * @return polar-encoded bytes ready to write to disk
     */
    public static byte[] serializeRegion(
            @NotNull RegionManager.RegionEntry entry,
            int regionSize) {

        PolarWorld originalWorld = entry.getWorld();

        Map<Long, PolarChunk> chunkMap = new HashMap<>();
        if (originalWorld != null && originalWorld.chunks() != null) {
            for (PolarChunk chunk : originalWorld.chunks()) {
                chunkMap.put(packCoords(chunk.x(), chunk.z()), chunk);
            }
        }

        for (PolarChunk dirtyChunk : entry.getDirtyChunks().values()) {
            chunkMap.put(packCoords(dirtyChunk.x(), dirtyChunk.z()), dirtyChunk);
        }

        PolarWorld.CompressionType compression = originalWorld != null
                ? originalWorld.compression()
                : PolarWorld.CompressionType.ZSTD;
        byte minSection = originalWorld != null ? originalWorld.minSection() : (byte) -4;
        byte maxSection = originalWorld != null ? originalWorld.maxSection() : (byte) 19;
        byte[] userData = originalWorld != null ? originalWorld.userData() : new byte[0];

        PolarWorld newWorld = new PolarWorld(
                PolarWorld.LATEST_VERSION,
                MinecraftServer.DATA_VERSION,
                compression,
                minSection,
                maxSection,
                userData,
                new ArrayList<>(chunkMap.values())
        );

        return PolarWriter.write(newWorld);
    }

    /**
     * Converts a Minestom {@link Chunk} to a {@link PolarChunk}.
     */
    public static @NotNull PolarChunk toPolarChunk(@NotNull Chunk chunk) {
        chunk.lockReadLock();
        try {
            return read(chunk);
        } finally {
            chunk.unlockReadLock();
        }
    }

    private static @NotNull PolarChunk read(@NotNull Chunk chunk) {
        int minSection = chunk.getMinSection();
        int maxSection = chunk.getMaxSection();
        int sectionCount = maxSection - minSection;

        PolarSection[] sections = new PolarSection[sectionCount];
        for (int i = 0; i < sectionCount; i++) {
            int sectionY = minSection + i;
            sections[i] = toPolarSection(chunk, sectionY);
        }

        return new PolarChunk(
                chunk.getChunkX(),
                chunk.getChunkZ(),
                sections,
                blockEntities(chunk),
                new int[32][],
                new byte[0]
        );
    }

    /**
     * Converts a single section of a Minestom chunk to a {@link PolarSection}.
     */
    private static @NotNull PolarSection toPolarSection(@NotNull Chunk chunk, int sectionY) {
        int baseY = sectionY * 16;

        List<String> blockPaletteList = new ArrayList<>();
        Map<String, Integer> blockPaletteIndex = new HashMap<>();
        int[] blockData = new int[4096];
        boolean isEmpty = true;

        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    Block block = chunk.getBlock(x, baseY + y, z);
                    String blockName = block.state();

                    int paletteIdx = blockPaletteIndex.computeIfAbsent(blockName, name -> {
                        int idx = blockPaletteList.size();
                        blockPaletteList.add(name);
                        return idx;
                    });

                    blockData[y * 256 + z * 16 + x] = paletteIdx;

                    if (!block.air()) {
                        isEmpty = false;
                    }
                }
            }
        }

        List<String> biomePalette = new ArrayList<>();
        int[] biomeData = new int[PolarSection.BIOME_PALETTE_SIZE];
        for (int i = 0; i < biomeData.length; i++) {
            String biome = chunk.getBiome(i & 15, baseY + (i >> 8), i >> 4 & 15).name();
            int index = biomePalette.indexOf(biome);
            if (index == -1) {
                index = biomePalette.size();
                biomePalette.add(biome);
            }
            biomeData[i] = index;
        }

        return new PolarSection(
                blockPaletteList.toArray(new String[0]),
                isEmpty && blockPaletteList.size() == 1 ? null : blockData,
                biomePalette.toArray(new String[0]),
                biomePalette.size() == 1 ? null : biomeData,
                PolarSection.LightContent.MISSING,
                null,
                PolarSection.LightContent.MISSING,
                null
        );
    }

    private static @NotNull List<PolarChunk.BlockEntity> blockEntities(@NotNull Chunk chunk) {
        List<PolarChunk.BlockEntity> found = new ArrayList<>();
        for (int y = chunk.getMinSection() * 16; y < chunk.getMaxSection() * 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    // Only blocks with a handler or NBT are cached.
                    Block block = chunk.getBlock(x, y, z, Block.Getter.Condition.CACHED);
                    if (block == null || block.handler() == null && !block.hasNbt()) continue;
                    String handler = block.handler() == null ? null : block.handler().getKey().asString();
                    found.add(new PolarChunk.BlockEntity(x, y, z, handler, block.nbt()));
                }
            }
        }
        return found;
    }

    private static long packCoords(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }
}
