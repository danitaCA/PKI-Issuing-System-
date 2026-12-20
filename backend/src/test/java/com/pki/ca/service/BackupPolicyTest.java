package com.pki.ca.service;

import java.nio.file.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BackupPolicyTest {
    @Test void rejectTraversalAndUnmanagedLocations(@org.junit.jupiter.api.io.TempDir Path folder) throws Exception {
        Path root=folder.toRealPath();
        assertEquals(root.resolve("allowed"),RecoveryVault.managed(root,root.resolve("allowed").toString()));
        assertThrows(IllegalStateException.class,()->RecoveryVault.managed(root,root.resolve("../other").toString()));
        assertThrows(IllegalStateException.class,()->RecoveryVault.managed(root,root.getParent().resolve("outside").toString()));
        assertThrows(IllegalStateException.class,()->RecoveryVault.managed(root,"relative"));
    }

    @Test void minimumRetentionCannotBeShortened() {
        assertEquals(35,RecoveryVault.retention(35));
        assertThrows(IllegalStateException.class,()->RecoveryVault.retention(34));
        assertThrows(IllegalStateException.class,()->RecoveryVault.retention(-1));
    }
}
