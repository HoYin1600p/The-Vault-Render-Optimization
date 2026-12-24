package dev.hoyin1600p.vault_render_optimization.mixin;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.hoyin1600p.vault_render_optimization.client.entity.ClientPushPolicy;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

class ClientLivingEntityCollisionMixinTest {
    @Test
    void preservesPushbackWhenEntityIntersectsLocalPlayer() {
        AABB player = new AABB(0.0, 0.0, 0.0, 0.6, 1.8, 0.6);
        AABB overlappingMob = new AABB(0.4, 0.0, 0.0, 1.0, 1.8, 0.6);
        AABB distantMob = new AABB(5.0, 0.0, 0.0, 5.6, 1.8, 0.6);

        assertFalse(ClientPushPolicy.shouldSkipClientPush(
                true, true, false, overlappingMob, player));
        assertTrue(ClientPushPolicy.shouldSkipClientPush(
                true, true, false, distantMob, player));
        assertTrue(ClientPushPolicy.shouldSkipClientPush(
                true, true, false, overlappingMob, null));
    }

    @Test
    void neverSkipsServerSideLocalPlayerOrWhenDisabled() {
        AABB player = new AABB(0.0, 0.0, 0.0, 0.6, 1.8, 0.6);
        AABB distantMob = new AABB(10.0, 0.0, 0.0, 10.6, 1.8, 0.6);

        assertFalse(ClientPushPolicy.shouldSkipClientPush(
                false, true, false, distantMob, player));
        assertFalse(ClientPushPolicy.shouldSkipClientPush(
                true, false, false, distantMob, player));
        assertFalse(ClientPushPolicy.shouldSkipClientPush(
                true, true, true, distantMob, player));
    }
}
