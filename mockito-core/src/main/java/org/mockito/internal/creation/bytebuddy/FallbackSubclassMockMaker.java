/*
 * Copyright (c) 2026 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockito.internal.creation.bytebuddy;

import java.io.ObjectStreamClass;

import org.mockito.invocation.MockHandler;
import org.mockito.mock.SerializableMode;
import org.mockito.mock.MockCreationSettings;

/** An opt-in subclass mock maker that retries with superclass loaders after a missing-class linkage failure. */
public class FallbackSubclassMockMaker extends ByteBuddyMockMaker {

    private final SubclassByteBuddyMockMaker fallback =
            new SubclassByteBuddyMockMaker(ModuleHandler.make(), true);

    @Override
    public <T> T createMock(MockCreationSettings<T> settings, MockHandler<T> handler) {
        try {
            return super.createMock(settings, handler);
        } catch (NoClassDefFoundError failure) {
            if (!SubclassBytecodeGenerator.hasDistinctSuperclassLoaders(settings.getTypeToMock())) {
                throw failure;
            }
            return fallback.createMock(settings, handler);
        }
    }

    @Override
    public <T> Class<? extends T> createMockType(MockCreationSettings<T> settings) {
        try {
            Class<? extends T> mockType = super.createMockType(settings);
            validateSerializationDescriptor(settings, mockType);
            return mockType;
        } catch (NoClassDefFoundError failure) {
            if (!SubclassBytecodeGenerator.hasDistinctSuperclassLoaders(settings.getTypeToMock())) {
                throw failure;
            }
            Class<? extends T> mockType = fallback.createMockType(settings);
            validateSerializationDescriptor(settings, mockType);
            return mockType;
        }
    }

    private static void validateSerializationDescriptor(
            MockCreationSettings<?> settings, Class<?> mockType) {
        if (settings.getSerializableMode() == SerializableMode.ACROSS_CLASSLOADERS) {
            ObjectStreamClass.lookup(mockType);
        }
    }

    @Override
    public void clearAllCaches() {
        super.clearAllCaches();
        fallback.clearAllCaches();
    }
}
