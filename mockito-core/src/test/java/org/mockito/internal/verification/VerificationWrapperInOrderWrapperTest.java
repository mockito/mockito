/*
 * Copyright (c) 2026 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockito.internal.verification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;

import java.util.Collections;

import org.junit.Test;
import org.mockito.internal.InOrderImpl;
import org.mockito.verification.Timeout;
import org.mockitousage.IMethods;

public class VerificationWrapperInOrderWrapperTest {

    @Test
    public void should_time_an_in_order_timeout_in_a_single_layer() {
        IMethods mock = mock(IMethods.class);
        InOrderImpl inOrder = new InOrderImpl(Collections.singletonList(mock));

        VerificationWrapperInOrderWrapper wrapper =
                new VerificationWrapperInOrderWrapper((Timeout) timeout(100), inOrder);

        // A second timed layer inside the first would start a new window on the final pass at
        // the deadline, and accept an invocation that arrives up to one timeout late.
        Timeout timed = (Timeout) wrapper.getDelegate();
        assertThat(timed.wrappedVerification.getDelegate()).isInstanceOf(InOrderWrapper.class);
    }
}
