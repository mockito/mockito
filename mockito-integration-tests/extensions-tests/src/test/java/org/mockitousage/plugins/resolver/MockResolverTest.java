/*
 * Copyright (c) 2020 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockitousage.plugins.resolver;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@MockitoSettings(strictness = Strictness.WARN)
@ExtendWith(MockitoExtension.class)
class MockResolverTest {

    @Test
    void mock_resolver_can_unwrap_mocked_instance() {
        Foo mock = mock(Foo.class), wrapper = new MockWrapper(mock);
        when(wrapper.doIt()).thenReturn(123);
        assertThat(mock.doIt()).isEqualTo(123);
        assertThat(wrapper.doIt()).isEqualTo(123);
        verify(wrapper, times(2)).doIt();
    }

    @Test
    void reentrant_resolver_cannot_steal_pending_verification() {
        Foo mock = mock(Foo.class, withSettings().verboseLogging());
        Foo wrapper = new MockWrapper(mock);
        mock.doIt();

        Foo verification = verify(wrapper);
        // Unwrapping the wrapper during method selection reenters the mock.
        // The nested call must run as an ordinary invocation and must not
        // consume the verification pending for doIt().
        MyMockResolver.reenterOnce(mock::other);
        verification.doIt();

        verify(mock).other();
    }

    interface Foo {
        int doIt();

        int other();
    }

    static class MockWrapper implements Foo {

        private final Foo mock;

        MockWrapper(Foo mock) {
            this.mock = mock;
        }

        Object getMock() {
            return mock;
        }

        @Override
        public int doIt() {
            return mock.doIt();
        }

        @Override
        public int other() {
            return mock.other();
        }
    }
}
