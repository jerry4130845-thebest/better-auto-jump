package dev.betterautojump;

// Compile against the published JAR without loading the Minecraft runtime.
final class SkeletonSmoke {
    static void checkModId() {
        assert "betterautojump".equals(Betterautojump.MODID);
    }
}
