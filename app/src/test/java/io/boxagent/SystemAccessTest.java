package io.boxagent;

import org.junit.Test;
import static org.junit.Assert.*;

public class SystemAccessTest {
    @Test public void successfulRootIdentity() {
        assertTrue(SystemAccess.verified(0,"uid=0(root) gid=0(root) groups=0(root)"));
        assertTrue(SystemAccess.verified(0,"uid=0 gid=0"));
    }
    @Test public void rejectOtherIdentities() {
        assertFalse(SystemAccess.verified(0,"uid=2000(shell) gid=0(root)"));
        assertFalse(SystemAccess.verified(0,"uid=10001(u0_a1)"));
        assertFalse(SystemAccess.verified(0,"uid=01"));
    }
    @Test public void requireExitAndOutput() {
        assertFalse(SystemAccess.verified(1,"uid=0(root)"));
        assertFalse(SystemAccess.verified(0,""));
        assertFalse(SystemAccess.verified(0,"permission denied"));
    }
}
