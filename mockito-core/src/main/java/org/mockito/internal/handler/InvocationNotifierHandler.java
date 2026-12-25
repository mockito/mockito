/*
 * Copyright (c) 2007 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockito.internal.handler;

import static org.mockito.internal.exceptions.Reporter.invocationListenerThrewException;
import static org.mockito.internal.progress.ThreadSafeMockingProgress.mockingProgress;

import java.util.List;

import org.mockito.internal.debugging.VerboseMockInvocationLogger;
import org.mockito.internal.util.MockUtil;
import org.mockito.internal.verification.MockAwareVerificationMode;
import org.mockito.invocation.Invocation;
import org.mockito.invocation.InvocationContainer;
import org.mockito.invocation.MockHandler;
import org.mockito.listeners.InvocationListener;
import org.mockito.mock.MockCreationSettings;
import org.mockito.verification.VerificationMode;

/**
 * Handler, that call all listeners wanted for this mock, before delegating it
 * to the parameterized handler.
 */
class InvocationNotifierHandler<T> implements MockHandler<T> {

    private final List<InvocationListener> invocationListeners;
    private final MockHandler<T> mockHandler;

    public InvocationNotifierHandler(MockHandler<T> mockHandler, MockCreationSettings<T> settings) {
        this.mockHandler = mockHandler;
        this.invocationListeners = settings.getInvocationListeners();
    }

    @Override
    public Object handle(Invocation invocation) throws Throwable {
        // Determine this before delegating: the delegate consumes the pending
        // verification mode while handling the call.
        boolean verification = isVerification(invocation);
        Object returnedValue;
        try {
            returnedValue = mockHandler.handle(invocation);
        } catch (Throwable t) {
            notifyMethodCallException(invocation, t, verification);
            throw t;
        }
        // Notify success outside the try block: a listener throwing here is
        // not a delegate failure and must not trigger a second, erroneous
        // exception report to the listeners already notified.
        notifyMethodCall(invocation, returnedValue, verification);
        return returnedValue;
    }

    /**
     * Whether this call is the method selection of a {@code verify(...)} on
     * this mock, rather than an interaction with the mock. A verification
     * started on a different mock does not count: the call is then a regular
     * invocation, mirroring how {@link MockHandlerImpl} treats it.
     */
    private boolean isVerification(Invocation invocation) {
        VerificationMode verificationMode = mockingProgress().peekVerificationMode();
        return verificationMode instanceof MockAwareVerificationMode
                && MockUtil.areSameMocks(
                        ((MockAwareVerificationMode) verificationMode).getMock(),
                        invocation.getMock());
    }

    private void notifyMethodCall(
            Invocation invocation, Object returnValue, boolean verification) {
        for (InvocationListener listener : invocationListeners) {
            if (verification && listener instanceof VerboseMockInvocationLogger) {
                // Verbose logging exists to debug interactions with the mock.
                // Logging the verification itself as an invocation duplicates
                // the entry for the verified call and misleads that debugging.
                // Custom listeners keep receiving every call, as documented.
                continue;
            }
            try {
                listener.reportInvocation(
                        new NotifiedMethodInvocationReport(invocation, returnValue));
            } catch (Throwable listenerThrowable) {
                throw invocationListenerThrewException(listener, listenerThrowable);
            }
        }
    }

    private void notifyMethodCallException(
            Invocation invocation, Throwable exception, boolean verification) {
        for (InvocationListener listener : invocationListeners) {
            if (verification && listener instanceof VerboseMockInvocationLogger) {
                continue;
            }
            try {
                listener.reportInvocation(
                        new NotifiedMethodInvocationReport(invocation, exception));
            } catch (Throwable listenerThrowable) {
                throw invocationListenerThrewException(listener, listenerThrowable);
            }
        }
    }

    @Override
    public MockCreationSettings<T> getMockSettings() {
        return mockHandler.getMockSettings();
    }

    @Override
    public InvocationContainer getInvocationContainer() {
        return mockHandler.getInvocationContainer();
    }
}
