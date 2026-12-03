package com.medirdv.profile.security;

import com.medirdv.profile.core.ProfileException;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class InsuranceNumberEncryptionTest {
    @Test void readsOwnCiphertextAndFailsClosedForWrongKey() {
        InsuranceNumberEncryption original = new InsuranceNumberEncryption("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=");
        InsuranceNumberEncryption other = new InsuranceNumberEncryption("AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE=");
        String stored = original.encrypt("DEMO-ACTIVE");
        assertEquals("DEMO-ACTIVE", original.decrypt(stored));
        assertEquals("PROFILE_DATA_UNAVAILABLE", assertThrows(ProfileException.class, () -> other.decrypt(stored)).code());
        assertNull(original.decrypt(null));
    }
}
