/*
 * Copyright (c) 2026 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockitousage.annotation;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mockStatic;

import java.util.List;

import org.junit.Test;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.MockitoAnnotations;
import org.mockito.Spy;
import org.mockito.exceptions.base.MockitoException;

public class ScopedMockCleanupOnFailedOpenMocksTest {

    @Test
    public void closes_static_mock_when_a_later_field_of_the_same_class_fails() {
        assertThatThrownBy(() -> MockitoAnnotations.openMocks(new WithBadCaptor()))
                .isInstanceOf(MockitoException.class)
                .hasMessageContaining("notACaptor");

        assertThatCode(() -> mockStatic(StaticOne.class).close()).doesNotThrowAnyException();
    }

    @Test
    public void closes_static_mock_when_a_spy_fails_to_initialize() {
        assertThatThrownBy(() -> MockitoAnnotations.openMocks(new WithFailingSpy()))
                .isInstanceOf(MockitoException.class)
                .hasMessageContaining("failingSpy");

        assertThatCode(() -> mockStatic(StaticTwo.class).close()).doesNotThrowAnyException();
    }

    @Test
    public void closes_static_mock_when_a_super_class_field_fails() {
        assertThatThrownBy(() -> MockitoAnnotations.openMocks(new SubclassOfBadCaptorBase()))
                .isInstanceOf(MockitoException.class)
                .hasMessageContaining("notACaptorInBase");

        assertThatCode(() -> mockStatic(StaticThree.class).close()).doesNotThrowAnyException();
    }

    @Test
    public void closes_static_mock_when_mock_injection_fails() {
        assertThatThrownBy(() -> MockitoAnnotations.openMocks(new WithFailingInjection()))
                .isInstanceOf(MockitoException.class)
                .hasMessageContaining("failingInjection");

        assertThatCode(() -> mockStatic(StaticFour.class).close()).doesNotThrowAnyException();
    }

    static class StaticOne {
        static String value() {
            return "one";
        }
    }

    static class StaticTwo {
        static String value() {
            return "two";
        }
    }

    static class StaticThree {
        static String value() {
            return "three";
        }
    }

    static class StaticFour {
        static String value() {
            return "four";
        }
    }

    static class ThrowingConstructor {
        ThrowingConstructor() {
            throw new IllegalStateException("constructor failure");
        }
    }

    static class WithBadCaptor {
        @Mock MockedStatic<StaticOne> staticOne;

        @Captor List<?> notACaptor;
    }

    static class WithFailingSpy {
        @Mock MockedStatic<StaticTwo> staticTwo;

        @Spy ThrowingConstructor failingSpy;
    }

    static class BadCaptorBase {
        @Captor List<?> notACaptorInBase;
    }

    static class SubclassOfBadCaptorBase extends BadCaptorBase {
        @Mock MockedStatic<StaticThree> staticThree;
    }

    static class WithFailingInjection {
        @Mock MockedStatic<StaticFour> staticFour;

        @InjectMocks ThrowingConstructor failingInjection;
    }
}
