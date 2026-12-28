/*
 * Copyright (c) 2026 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockito.internal.creation.bytebuddy;

import org.mockito.invocation.MockHandler;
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
            return super.createMockType(settings);
        } catch (NoClassDefFoundError failure) {
            if (!SubclassBytecodeGenerator.hasDistinctSuperclassLoaders(settings.getTypeToMock())) {
                throw failure;
            }
            return fallback.createMockType(settings);
        }
    }

    @Override
    public void clearAllCaches() {
        super.clearAllCaches();
        fallback.clearAllCaches();
    }
}
