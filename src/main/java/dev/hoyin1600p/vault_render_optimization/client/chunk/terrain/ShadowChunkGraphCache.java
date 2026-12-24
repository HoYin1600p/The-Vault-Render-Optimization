package dev.hoyin1600p.vault_render_optimization.client.chunk.terrain;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Pure cache-validity state machine for Oculus's shadow-pass chunk graph inside Embeddium.
 *
 * <p>Oculus normally forces {@code lastCameraX = Double.NaN} during the shadow pass so the shadow
 * chunk graph rebuilds on every single frame (90-100+/sec) to track slow celestial rotation.
 * When the player is stationary and no chunks have loaded, unloaded, or rebuilt, reusing the
 * shadow graph for a few ticks eliminates almost all shadow-pass BFS traversal while still
 * invalidating immediately on camera motion, camera rotation, chunk changes, {@code /time set},
 * render-distance/culling changes, or elapsed refresh ticks.</p>
 */
public final class ShadowChunkGraphCache {
    /** 0.25-block movement radius before triggering an immediate shadow graph rebuild. */
    public static final double MAX_POS_DELTA_SQ = 0.0625D;
    /** 0.5-degree camera yaw/pitch delta before triggering an immediate shadow graph rebuild. */
    public static final float MAX_ROT_DELTA_DEG = 0.5F;
    /** ~0.18-degree celestial angle delta (~12 ticks of normal sun motion; catches /time set immediately). */
    public static final float MAX_TIME_OF_DAY_DELTA = 0.0005F;
    /** 50 ms per game tick wall-clock upper bound when game time is paused/frozen. */
    public static final long NANOS_PER_TICK = 50_000_000L;

    private static final AtomicInteger GLOBAL_INVALIDATION_GEN = new AtomicInteger(1);

    private boolean valid;
    private int globalGen;
    private int terrainMutationGen;
    private double camX, camY, camZ;
    private float yaw, pitch;
    private float fogDistance;
    private float projM00;
    private float projM11;
    private boolean spectator;
    private int renderDistance;
    private boolean smartCull;
    private long gameTime;
    private long wallNanos;
    private float timeOfDay;

    /** Invalidates all live shadow graph caches (e.g. when config toggles or section culling change). */
    public static void invalidateAll() {
        GLOBAL_INVALIDATION_GEN.incrementAndGet();
    }

    public boolean canReuse(int terrainMutationGen,
                            double camX, double camY, double camZ,
                            float yaw, float pitch,
                            float fogDistance,
                            float projM00, float projM11,
                            boolean spectator, int renderDistance, boolean smartCull,
                            long gameTime, long wallNanos, float timeOfDay,
                            int refreshTicks) {
        if (!this.valid || refreshTicks < 1) {
            return false;
        }
        if (this.globalGen != GLOBAL_INVALIDATION_GEN.get()
                || this.terrainMutationGen != terrainMutationGen
                || this.spectator != spectator
                || this.renderDistance != renderDistance
                || this.smartCull != smartCull
                || Float.compare(this.fogDistance, fogDistance) != 0
                || Float.compare(this.projM00, projM00) != 0
                || Float.compare(this.projM11, projM11) != 0) {
            return false;
        }

        double dx = camX - this.camX;
        double dy = camY - this.camY;
        double dz = camZ - this.camZ;
        if (dx * dx + dy * dy + dz * dz > MAX_POS_DELTA_SQ) {
            return false;
        }

        if (wrappedAngleDeltaDegrees(yaw, this.yaw) > MAX_ROT_DELTA_DEG
                || Math.abs(pitch - this.pitch) > MAX_ROT_DELTA_DEG) {
            return false;
        }

        if (wrappedUnitCycleDelta(timeOfDay, this.timeOfDay) > MAX_TIME_OF_DAY_DELTA) {
            return false;
        }

        long elapsedTicks = gameTime - this.gameTime;
        if (elapsedTicks < 0L || elapsedTicks >= refreshTicks) {
            return false;
        }

        long elapsedNanos = wallNanos - this.wallNanos;
        long maxNanos = (long) refreshTicks * NANOS_PER_TICK;
        return elapsedNanos >= 0L && elapsedNanos < maxNanos;
    }

    public void record(int terrainMutationGen,
                       double camX, double camY, double camZ,
                       float yaw, float pitch,
                       float fogDistance,
                       float projM00, float projM11,
                       boolean spectator, int renderDistance, boolean smartCull,
                       long gameTime, long wallNanos, float timeOfDay) {
        this.valid = true;
        this.globalGen = GLOBAL_INVALIDATION_GEN.get();
        this.terrainMutationGen = terrainMutationGen;
        this.camX = camX;
        this.camY = camY;
        this.camZ = camZ;
        this.yaw = yaw;
        this.pitch = pitch;
        this.fogDistance = fogDistance;
        this.projM00 = projM00;
        this.projM11 = projM11;
        this.spectator = spectator;
        this.renderDistance = renderDistance;
        this.smartCull = smartCull;
        this.gameTime = gameTime;
        this.wallNanos = wallNanos;
        this.timeOfDay = timeOfDay;
    }

    public void invalidate() {
        this.valid = false;
    }

    public static float wrappedAngleDeltaDegrees(float a, float b) {
        float diff = (a - b) % 360.0F;
        if (diff > 180.0F) diff -= 360.0F;
        if (diff < -180.0F) diff += 360.0F;
        return Math.abs(diff);
    }

    public static float wrappedUnitCycleDelta(float a, float b) {
        float diff = (a - b) % 1.0F;
        if (diff > 0.5F) diff -= 1.0F;
        if (diff < -0.5F) diff += 1.0F;
        return Math.abs(diff);
    }
}
