/*
 * Copyright (c) 2026 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockito.osgitest.testbundle;

import java.io.ObjectStreamClass;
import java.io.Serializable;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockMakers;
import org.mockito.Mockito;
import org.mockito.invocation.MockHandler;
import org.mockito.mock.MockCreationSettings;
import org.mockito.mock.SerializableMode;
import org.mockito.osgitest.otherbundle.SuperclassWithForeignType;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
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

    public abstract static class AbstractSubclassOfForeignSuperclass
            extends SuperclassWithForeignType {
        public abstract String abstractName();
    }

    @Test
    public void inline_maker_mocks_concrete_subclass() {
        SubclassOfForeignSuperclass mock =
                mock(
                        SubclassOfForeignSuperclass.class,
                        withSettings().mockMaker(MockMakers.INLINE));
        assertSame(SubclassOfForeignSuperclass.class, mock.getClass());
        when(mock.name()).thenReturn("mocked");
        assertEquals("mocked", mock.name());
    }

    @Test
    public void inline_maker_spies_on_concrete_subclass() {
        SubclassOfForeignSuperclass spy =
                mock(
                        SubclassOfForeignSuperclass.class,
                        withSettings()
                                .mockMaker(MockMakers.INLINE)
                                .spiedInstance(new SubclassOfForeignSuperclass())
                                .defaultAnswer(Mockito.CALLS_REAL_METHODS));
        assertSame(SubclassOfForeignSuperclass.class, spy.getClass());
        assertEquals("super", spy.name());
    }

    @Test
    public void inline_maker_mocks_abstract_subclass() {
        AbstractSubclassOfForeignSuperclass mock =
                mock(
                        AbstractSubclassOfForeignSuperclass.class,
                        withSettings().mockMaker(MockMakers.INLINE));
        assertNotSame(AbstractSubclassOfForeignSuperclass.class, mock.getClass());
        when(mock.abstractName()).thenReturn("abstract");
        when(mock.name()).thenReturn("mocked");
        assertEquals("abstract", mock.abstractName());
        assertEquals("mocked", mock.name());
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

    // The fallback maker and its settings live in Mockito internal packages, which are
    // not exported to this bundle, so they are loaded through Mockito's own class loader.
    @Test
    public void fallback_createMockType_resolves_descriptor_for_fresh_maker() throws Exception {
        Object mockMaker = fallbackMaker();

        Class<? extends SubclassOfForeignSuperclass> mockType =
                createMockType(mockMaker, acrossClassloadersSettings());

        assertNotNull(ObjectStreamClass.lookup(mockType));
    }

    @Test
    public void fallback_createMockType_resolves_descriptor_when_ordinary_class_was_cached()
            throws Exception {
        Object mockMaker = fallbackMaker();
        MockCreationSettings<SubclassOfForeignSuperclass> settings = acrossClassloadersSettings();

        // An earlier creation attempt on this same maker primes its ordinary cache;
        // createMockType must still not hand back that ordinary class.
        Method createMock =
                mockMaker
                        .getClass()
                        .getMethod("createMock", MockCreationSettings.class, MockHandler.class);
        MockHandler handler =
                (MockHandler)
                        Proxy.newProxyInstance(
                                MockHandler.class.getClassLoader(),
                                new Class<?>[] {MockHandler.class},
                                (proxy, method, args) -> null);
        createMock.invoke(mockMaker, settings, handler);

        Class<? extends SubclassOfForeignSuperclass> mockType =
                createMockType(mockMaker, acrossClassloadersSettings());

        assertNotNull(ObjectStreamClass.lookup(mockType));
    }

    private static Object fallbackMaker() throws Exception {
        return Class.forName(
                        "org.mockito.internal.creation.bytebuddy.FallbackSubclassMockMaker",
                        true,
                        Mockito.class.getClassLoader())
                .getDeclaredConstructor()
                .newInstance();
    }

    @SuppressWarnings("unchecked")
    private static MockCreationSettings<SubclassOfForeignSuperclass> acrossClassloadersSettings()
            throws Exception {
        Class<?> settingsType =
                Class.forName(
                        "org.mockito.internal.creation.settings.CreationSettings",
                        true,
                        Mockito.class.getClassLoader());
        Object settings = settingsType.getDeclaredConstructor().newInstance();
        settingsType
                .getMethod("setTypeToMock", Class.class)
                .invoke(settings, SubclassOfForeignSuperclass.class);
        settingsType
                .getMethod("setSerializableMode", SerializableMode.class)
                .invoke(settings, SerializableMode.ACROSS_CLASSLOADERS);
        // Serializable as an extra interface mirrors what mock() settings prepare for
        // ACROSS_CLASSLOADERS, so the generated type actually has a stream descriptor.
        settingsType
                .getMethod("setExtraInterfaces", java.util.Set.class)
                .invoke(settings, java.util.Collections.singleton(Serializable.class));
        return (MockCreationSettings<SubclassOfForeignSuperclass>) settings;
    }

    @SuppressWarnings("unchecked")
    private static Class<? extends SubclassOfForeignSuperclass> createMockType(
            Object mockMaker, MockCreationSettings<SubclassOfForeignSuperclass> settings)
            throws Exception {
        Method createMockType =
                mockMaker.getClass().getMethod("createMockType", MockCreationSettings.class);
        return (Class<? extends SubclassOfForeignSuperclass>)
                createMockType.invoke(mockMaker, settings);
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
