package dev.hoyin1600p.vault_render_optimization.client.entity;

import net.minecraft.world.phys.AABB;

/**
 * Pure pushback eligibility helper for {@code ClientLivingEntityCollisionMixin}.
 * Lives outside the mixin class because Mixin 0.8.5 forbids non-private static methods in mixins.
 */
public final class ClientPushPolicy {
    private ClientPushPolicy() {
    }

    /**
     * On the client, {@code EntitySelector.pushableBy} only matches the local player, so all
     * vanilla player pushback originates from non-local entities whose bounding box intersects
     * the local player's.
     */
    public static boolean shouldSkipClientPush(
            boolean optimizationsEnabled,
            boolean clientSide,
            boolean isLocalPlayer,
            AABB entityBox,
            AABB localPlayerBox
    ) {
        if (!optimizationsEnabled || !clientSide || isLocalPlayer) {
            return false;
        }
        return localPlayerBox == null || !entityBox.intersects(localPlayerBox);
    }
}
