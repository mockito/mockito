/*
 * Copyright (c) 2007 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockito.internal.progress;

import java.util.Set;

import org.mockito.invocation.Location;

import org.mockito.listeners.MockitoListener;
import org.mockito.listeners.VerificationListener;
import org.mockito.mock.MockCreationSettings;
import org.mockito.stubbing.OngoingStubbing;
import org.mockito.verification.VerificationMode;
import org.mockito.verification.VerificationStrategy;

public interface MockingProgress {

    void reportOngoingStubbing(OngoingStubbing<?> ongoingStubbing);

    OngoingStubbing<?> pullOngoingStubbing();

    Set<VerificationListener> verificationListeners();

    void verificationStarted(VerificationMode verificationMode);

    VerificationMode pullVerificationMode();

    /**
     * Returns the verification mode that is currently in progress, if any,
     * without consuming it. Unlike {@link #pullVerificationMode()}, the
     * verification remains pending for the handler that performs it.
     *
     * @return the pending verification mode, or {@code null} when no
     *     verification is in progress
     */
    VerificationMode peekVerificationMode();

    void stubbingStarted(StubbingStyle style);

    void stubbingCompleted();

    void validateState();

    boolean isAwaitingStubbingTarget();

    /** Ends target selection while leaving the stubbing unfinished until the method is supplied. */
    void stubbingTargetSelectionCompleted();

    /**
     * Temporarily clears unfinished-stubbing tracking and returns the previous location.
     *
     * <p>Used during target selection so deep-stub invocations can run without triggering
     * unfinished-stubbing validation.
     *
     * @return previous stubbing location, or {@code null} when stubbing was not in progress
     */
    Location suspendStubbingInProgress();

    /**
     * Restores target selection and unfinished-stubbing tracking after
     * {@link #suspendStubbingInProgress()}.
     *
     * @param location value returned by {@link #suspendStubbingInProgress()}, may be {@code null}
     */
    void resumeStubbingInProgress(Location location);

    void reset();

    /**
     * Removes ongoing stubbing so that in case the framework is misused
     * state validation errors are more accurate
     */
    void resetOngoingStubbing();

    ArgumentMatcherStorage getArgumentMatcherStorage();

    void mockingStarted(Object mock, MockCreationSettings<?> settings);

    void mockingStarted(Class<?> mock, MockCreationSettings<?> settings);

    void singletonMockingStarted(Object mock, MockCreationSettings<?> settings);

    void addListener(MockitoListener listener);

    void removeListener(MockitoListener listener);

    void setVerificationStrategy(VerificationStrategy strategy);

    VerificationMode maybeVerifyLazily(VerificationMode mode);

    /**
     * Removes all listeners added via {@link #addListener(MockitoListener)}.
     */
    void clearListeners();
}
