/*
 * Copyright (c) 2026 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockito.osgitest.testbundle;

import java.io.ObjectStreamClass;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockMakers;
import org.mockito.Mockito;
import org.mockito.mock.SerializableMode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;
import static org.mockito.Mockito.reset;

/**
 * Regression test for <a href="https://github.com/mockito/mockito/issues/2694">#2694</a>:
 * mocking a class whose superclass is defined by another bundle (class loader) and
 * references a type that the mocking bundle cannot see must not fail with
 * {@link NoClassDefFoundError}.
 *
 * <p>Note: this test deliberately never touches {@code ForeignType} directly (not even
 * via a method call), so the test bundle has no import for its package. The reflective
 * invocation below only uses {@code java.lang} types.
 */
public class MockSubclassWithForeignSuperclassTest {

    private ClassLoader previousContextLoader;

    @Before
    public void useMockitoBundleLoaderForMockMaker() {
        previousContextLoader = Thread.currentThread().getContextClassLoader();
        Thread.currentThread().setContextClassLoader(Mockito.class.getClassLoader());
    }

    @After
    public void restoreContextLoader() {
        Thread.currentThread().setContextClassLoader(previousContextLoader);
    }

    @Test
    public void ordinary_subclass_maker_does_not_retry() {
        try {
            mock(SubclassOfForeignSuperclass.class, withSettings().mockMaker(MockMakers.SUBCLASS));
            fail("Expected a NoClassDefFoundError from the ordinary subclass maker");
        } catch (NoClassDefFoundError expected) {
            assertTrue(expected.getMessage().contains("ForeignType"));
        }
    }

    @Test
    public void opt_in_maker_mocks_subclass_whose_superclass_references_invisible_type()
            throws Exception {
        SubclassOfForeignSuperclass mock =
                mock(
                        SubclassOfForeignSuperclass.class,
                        withSettings().mockMaker(MockMakers.SUBCLASS_FALLBACK));

        when(mock.name()).thenReturn("mocked");
        assertEquals("mocked", mock.name());

        // The generated mock redeclares the inherited setForeignType method; resolving it
        // through the mock's own class loader must work as well.
        Class<?> foreignType =
                Class.forName(
                        "org.mockito.osgitest.depbundle.ForeignType",
                        false,
                        SubclassOfForeignSuperclass.class.getSuperclass().getClassLoader());
        Object result =
                mock.getClass()
                        .getMethod("setForeignType", foreignType)
                        .invoke(mock, new Object[] {null});
        assertNull(result);
        reset(mock);
        assertNull(mock.name());
    }

    @Test
    public void opt_in_maker_resolves_cross_classloader_serialization_descriptor() {
        SubclassOfForeignSuperclass mock =
                mock(
                        SubclassOfForeignSuperclass.class,
                        withSettings()
                                .mockMaker(MockMakers.SUBCLASS_FALLBACK)
                                .serializable(SerializableMode.ACROSS_CLASSLOADERS));
        assertNotNull(ObjectStreamClass.lookup(mock.getClass()));
    }

    @Test
    public void opt_in_maker_spies_on_subclass_whose_superclass_references_invisible_type() {
        SubclassOfForeignSuperclass spy =
                mock(
                        SubclassOfForeignSuperclass.class,
                        withSettings()
                                .mockMaker(MockMakers.SUBCLASS_FALLBACK)
                                .spiedInstance(new SubclassOfForeignSuperclass())
                                .defaultAnswer(Mockito.CALLS_REAL_METHODS));
        assertEquals("super", spy.name());
    }
}
