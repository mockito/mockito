/*
 * Copyright (c) 2020 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockitousage.plugins.resolver;

import org.mockito.plugins.MockResolver;

public class MyMockResolver implements MockResolver {

    private static Runnable reentry;

    /** Runs {@code action} once, the next time a wrapper is unwrapped. */
    static void reenterOnce(Runnable action) {
        reentry = action;
    }

    @Override
    public Object resolve(Object instance) {
        if (instance instanceof MockResolverTest.MockWrapper) {
            if (reentry != null) {
                Runnable action = reentry;
                reentry = null;
                action.run();
            }
            return ((MockResolverTest.MockWrapper) instance).getMock();
        }
        return instance;
    }
}
