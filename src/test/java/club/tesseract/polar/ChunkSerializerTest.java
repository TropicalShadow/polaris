package club.tesseract.polar;

import club.tesseract.polar.source.InMemoryRegionSource;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.minestom.server.MinecraftServer;
import net.minestom.server.instance.InstanceContainer;
import net.minestom.server.instance.block.Block;
import net.minestom.server.world.biome.Biome;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ChunkSerializerTest {

    @BeforeAll
    static void start() {
        MinecraftServer.init();
    }

    @Test
    void savedChunksKeepBlockStatesBiomesAndBlockEntities() {
        var source = new InMemoryRegionSource();
        source.put(new RegionKey(-1, 0), TestPolarHelper.emptyWorldBytes());
        var stairs = Block.OAK_STAIRS.withProperty("facing", "west").withProperty("half", "top");
        var chest = Block.CHEST.withNbt(CompoundBinaryTag.builder().putString("note", "kept").build());

        InstanceContainer world = open(source);
        var chunk = world.loadChunk(-2, 3).join();
        chunk.lockWriteLock();
        chunk.setBlock(1, 70, 2, stairs);
        chunk.setBlock(4, -64, 5, chest);
        chunk.setBiome(8, 70, 4, Biome.SWAMP);
        chunk.unlockWriteLock();
        var loader = (MultiPolarWorld) world.getChunkLoader();
        loader.saveChunk(chunk);
        loader.flushSync();
        loader.close();

        chunk = open(source).loadChunk(-2, 3).join();
        chunk.lockReadLock();
        assertEquals(stairs, chunk.getBlock(1, 70, 2));
        assertEquals("kept", chunk.getBlock(4, -64, 5).nbt().getString("note"));
        assertEquals(Biome.SWAMP, chunk.getBiome(8, 70, 4));
        assertEquals(Biome.PLAINS, chunk.getBiome(0, 70, 0));
        assertEquals(Biome.PLAINS, chunk.getBiome(4, 70, 8));
        assertTrue(chunk.getBlock(0, 200, 0).air());
        chunk.unlockReadLock();
    }

    private static InstanceContainer open(InMemoryRegionSource source) {
        var world = MinecraftServer.getInstanceManager().createInstanceContainer();
        world.setChunkLoader(MultiPolarWorld.builder().source(source).build());
        return world;
    }
}
