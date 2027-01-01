/*
 * Copyright (c) 2026 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockito.internal.configuration.plugins;

import static org.junit.Assert.assertEquals;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.mockito.MockMakers;
import org.mockito.internal.creation.bytebuddy.ByteBuddyMockMaker;
import org.mockito.internal.creation.bytebuddy.FallbackSubclassMockMaker;
import org.mockito.internal.creation.bytebuddy.InlineByteBuddyMockMaker;
import org.mockito.plugins.MockMaker;

public class FallbackMockMakerPluginTest {

    @Rule public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void ordinary_makers_are_unchanged() {
        DefaultMockitoPlugins plugins = new DefaultMockitoPlugins();
        assertEquals(
                InlineByteBuddyMockMaker.class,
                plugins.getDefaultPlugin(MockMaker.class).getClass());
        assertEquals(
                ByteBuddyMockMaker.class, plugins.getMockMaker(MockMakers.SUBCLASS).getClass());
        assertEquals(
                FallbackSubclassMockMaker.class,
                plugins.getMockMaker(MockMakers.SUBCLASS_FALLBACK).getClass());
    }

    @Test
    public void fallback_maker_is_selectable_through_the_extension_resource() throws Exception {
        Path root = folder.getRoot().toPath();
        Path config = root.resolve("mockito-extensions").resolve(MockMaker.class.getName());
        Files.createDirectories(config.getParent());
        Files.write(config, MockMakers.SUBCLASS_FALLBACK.getBytes(StandardCharsets.UTF_8));
        ClassLoader previous = Thread.currentThread().getContextClassLoader();
        String resourceName = "mockito-extensions/" + MockMaker.class.getName();
        try (URLClassLoader loader =
                new URLClassLoader(
                        new URL[] {root.toUri().toURL()}, MockMaker.class.getClassLoader()) {
                    @Override
                    public Enumeration<URL> getResources(String name) throws java.io.IOException {
                        if (resourceName.equals(name)) {
                            return findResources(name);
                        }
                        return super.getResources(name);
                    }
                }) {
            Thread.currentThread().setContextClassLoader(loader);
            MockMaker maker =
                    new PluginInitializer(
                                    new DefaultPluginSwitch(),
                                    DefaultMockitoPlugins.MOCK_MAKER_ALIASES)
                            .loadImpl(MockMaker.class);
            assertEquals(FallbackSubclassMockMaker.class, maker.getClass());
        } finally {
            Thread.currentThread().setContextClassLoader(previous);
        }
    }
}
