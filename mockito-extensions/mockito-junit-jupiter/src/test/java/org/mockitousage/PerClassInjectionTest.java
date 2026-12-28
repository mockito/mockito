/*
 * Copyright (c) 2026 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockitousage;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.RepetitionInfo;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@ExtendWith(MockitoExtension.class)
class PerClassInjectionTest {

    static class Service {
        final Runnable dependency;

        Service(Runnable dependency) {
            this.dependency = dependency;
        }
    }

    @Mock private Runnable dependency;
    @InjectMocks private Service service;
    private Service previous;

    private final Service supplied = new Service(() -> {});
    @InjectMocks private Service existing = supplied;

    @InjectMocks private Service replaced;

    @RepeatedTest(2)
    void preserves_a_replacement_between_invocations(RepetitionInfo repetition) {
        if (repetition.getCurrentRepetition() == 1) {
            replaced = supplied;
        } else {
            assertThat(replaced).isSameAs(supplied);
        }
    }

    @Nested
    @TestInstance(TestInstance.Lifecycle.PER_METHOD)
    class NestedTests {
        @RepeatedTest(2)
        void injects_the_current_mock_in_the_enclosing_test_instance() {
            assertThat(service.dependency).isSameAs(dependency);
        }
    }

    @RepeatedTest(2)
    void injects_the_current_mock_without_replacing_user_supplied_instances() {
        if (previous != null) {
            assertThat(dependency).isNotSameAs(previous.dependency);
        }
        previous = service;
        assertThat(existing).isSameAs(supplied);
        assertThat(service.dependency).isSameAs(dependency);
    }
}
