/*
 * Copyright (c) 2026 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockitousage.basicapi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import org.junit.Test;
import org.mockito.MockMakers;

public class FallbackSubclassMockMakerTest {

    static class PackagePrivateType {
        String value() {
            return "original";
        }
    }

    @Test
    public void opt_in_maker_preserves_package_private_access_when_no_retry_is_needed() {
        PackagePrivateType mock =
                mock(
                        PackagePrivateType.class,
                        withSettings().mockMaker(MockMakers.SUBCLASS_FALLBACK));
        assertSame(PackagePrivateType.class.getClassLoader(), mock.getClass().getClassLoader());
        when(mock.value()).thenReturn("mocked");
        assertEquals("mocked", mock.value());
        reset(mock);
        assertNull(mock.value());
    }
}
