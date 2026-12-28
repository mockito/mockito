/*
 * Copyright (c) 2026 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockitousage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.exceptions.base.MockitoException;
import org.mockito.junit.jupiter.MockitoExtension;

class PerClassInjectionFailureTest {

    @TestInstance(TestInstance.Lifecycle.PER_CLASS)
    @ExtendWith(MockitoExtension.class)
    static class Fixture {
        @Mock Runnable dependency;
        @InjectMocks PerClassInjectionTest.Service service;
        PerClassInjectionTest.Service lastSuccessful;

        @Test
        void remember_last_successful_injection() {
            lastSuccessful = service;
        }

        @Nested
        class InvalidFixture {
            @InjectMocks Runnable missingImplementation;

            @Test
            void cannot_start_session() {}
        }

        @AfterAll
        void retains_the_last_successful_target() {
            assertThat(service).isNotNull().isSameAs(lastSuccessful);
        }
    }

    @Test
    void restores_the_enclosing_target_when_nested_injection_fails() {
        SummaryGeneratingListener listener = new SummaryGeneratingListener();
        LauncherFactory.create()
                .execute(
                        LauncherDiscoveryRequestBuilder.request()
                                .selectors(selectClass(Fixture.class))
                                .build(),
                        listener);

        assertThat(listener.getSummary().getTestsSucceededCount()).isEqualTo(1);
        assertThat(listener.getSummary().getTestsFailedCount()).isEqualTo(1);
        assertThat(listener.getSummary().getFailures().get(0).getException())
                .isInstanceOf(MockitoException.class)
                .hasMessageContaining("missingImplementation");
        assertThat(listener.getSummary().getContainersFailedCount()).isZero();
    }
}
