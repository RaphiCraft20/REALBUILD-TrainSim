package de.raphi.create_trainsim.spawning;

import java.util.UUID;
import net.minecraft.nbt.NbtCompound;
import org.junit.Test;

import static org.junit.Assert.*;

public class TrainDeletionAllowlistTest {
    @Test
    public void permissionsAreExplicitAndFollowUuidRatherThanName() {
        TrainDeletionAllowlist allowlist = new TrainDeletionAllowlist();
        UUID admin = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        assertFalse(allowlist.contains(admin));
        assertTrue(allowlist.add(admin, "Admin"));
        assertTrue(allowlist.contains(admin));
        assertFalse(allowlist.contains(other));
        assertFalse(allowlist.add(admin, "RenamedAdmin"));
        assertEquals("RenamedAdmin", allowlist.entries().get(admin));
        assertTrue(allowlist.remove(admin));
        assertFalse(allowlist.contains(admin));
        assertFalse(allowlist.remove(admin));
    }

    @Test
    public void grantsAndRevocationsSurvivePersistence() {
        UUID retained = UUID.randomUUID();
        UUID revoked = UUID.randomUUID();
        TrainDeletionAllowlist allowlist = new TrainDeletionAllowlist();
        allowlist.add(retained, "Retained");
        allowlist.add(revoked, "Revoked");
        allowlist.remove(revoked);
        TrainDeletionAllowlist restored = TrainDeletionAllowlist.read(allowlist.writeNbt(new NbtCompound()));
        assertTrue(restored.contains(retained));
        assertFalse(restored.contains(revoked));
        assertEquals("Retained", restored.entries().get(retained));
    }
}
