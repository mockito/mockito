/*
 * Copyright (c) 2026 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockito.plugins;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.ref.WeakReference;
import java.net.URL;
import java.net.URLClassLoader;

import org.junit.Test;
import org.mockito.internal.configuration.plugins.Plugins;
import org.mockito.internal.creation.settings.CreationSettings;
import org.mockitoutil.VmArgAssumptions;

public class DoNotMockEnforcerTest {

    @Test
    public void should_not_keep_class_loader_of_checked_type_reachable() throws Exception {
        VmArgAssumptions.assumeVmArgNotPresent("-XX:+DisableExplicitGC");

        WeakReference<ClassLoader> classLoader = checkTypeOfDisposableClassLoader();

        for (int i = 0; i < 50 && classLoader.get() != null; i++) {
            System.gc();
            Thread.sleep(20);
        }

        assertThat(classLoader.get()).isNull();
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static WeakReference<ClassLoader> checkTypeOfDisposableClassLoader() throws Exception {
        URL testClasses = Mockable.class.getProtectionDomain().getCodeSource().getLocation();
        try (URLClassLoader classLoader = new URLClassLoader(new URL[] {testClasses}, null)) {
            Class<?> type = classLoader.loadClass(Mockable.class.getName());
            assertThat(type.getClassLoader()).isSameAs(classLoader);

            CreationSettings<?> settings = new CreationSettings<>().setTypeToMock((Class) type);
            assertThat(Plugins.getDoNotMockEnforcer().checkTypeForDoNotMockViolation(settings))
                    .isNull();
            return new WeakReference<>(classLoader);
        }
    }

    public static class Mockable {}
}
