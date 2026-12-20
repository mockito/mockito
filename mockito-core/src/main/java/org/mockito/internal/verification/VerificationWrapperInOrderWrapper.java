/*
 * Copyright (c) 2016 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockito.internal.verification;

import org.mockito.exceptions.base.MockitoException;
import org.mockito.internal.InOrderImpl;
import org.mockito.internal.verification.api.VerificationData;
import org.mockito.internal.verification.api.VerificationInOrderMode;
import org.mockito.verification.VerificationMode;

public class VerificationWrapperInOrderWrapper implements VerificationMode {
    private final VerificationMode delegate;

    public VerificationWrapperInOrderWrapper(
            VerificationWrapper<?> verificationWrapper, InOrderImpl inOrder) {
        VerificationMode verificationMode = verificationWrapper.wrappedVerification;

        VerificationMode inOrderWrappedVerificationMode =
                wrapInOrder(verificationWrapper, verificationMode, inOrder);

        delegate =
                verificationWrapper.copySelfWithNewVerificationMode(inOrderWrappedVerificationMode);
    }

    @Override
    public void verify(VerificationData data) {
        delegate.verify(data);
    }

    VerificationMode getDelegate() {
        return delegate;
    }

    private VerificationMode wrapInOrder(
            VerificationWrapper<?> verificationWrapper,
            VerificationMode verificationMode,
            InOrderImpl inOrder) {
        if (verificationMode instanceof VerificationInOrderMode) {
            final VerificationInOrderMode verificationInOrderMode =
                    (VerificationInOrderMode) verificationMode;
            return new InOrderWrapper(verificationInOrderMode, inOrder);
        }

        if (verificationMode instanceof VerificationOverTimeImpl) {
            final VerificationOverTimeImpl verificationOverTime =
                    (VerificationOverTimeImpl) verificationMode;
            if (verificationOverTime.isReturnOnSuccess()) {
                // copySelfWithNewVerificationMode wraps the result in the timed verification
                // again, so only the delegate is wrapped here. A second timed layer would start a
                // new window on the final pass at the deadline and accept late invocations.
                return wrapInOrder(
                        verificationWrapper, verificationOverTime.getDelegate(), inOrder);
            }
        }

        // TODO ugly exception message!!!
        throw new MockitoException(
                verificationMode.getClass().getSimpleName()
                        + " is not implemented to work with InOrder wrapped inside a "
                        + verificationWrapper.getClass().getSimpleName());
    }
}
