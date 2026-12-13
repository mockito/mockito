/*
 * Copyright (c) 2007 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockito.internal.handler;

import static org.mockito.internal.listeners.StubbingLookupNotifier.notifyStubbedAnswerLookup;
import static org.mockito.internal.progress.ThreadSafeMockingProgress.mockingProgress;

import org.mockito.Answers;
import org.mockito.internal.invocation.InvocationMatcher;
import org.mockito.internal.invocation.MatchersBinder;
import org.mockito.internal.stubbing.InvocationContainerImpl;
import org.mockito.internal.stubbing.OngoingStubbingImpl;
import org.mockito.internal.stubbing.StubbedInvocationMatcher;
import org.mockito.internal.stubbing.answers.DefaultAnswerValidator;
import org.mockito.internal.stubbing.defaultanswers.ReturnsDeepStubs;
import org.mockito.internal.util.MockUtil;
import org.mockito.internal.verification.MockAwareVerificationMode;
import org.mockito.internal.verification.VerificationDataImpl;
import org.mockito.invocation.Invocation;
import org.mockito.invocation.InvocationContainer;
import org.mockito.invocation.Location;
import org.mockito.invocation.MockHandler;
import org.mockito.mock.MockCreationSettings;
import org.mockito.stubbing.Answer;
import org.mockito.verification.VerificationMode;

/**
 * Invocation handler set on mock objects.
 *
 * @param <T> type of mock object to handle
 */
public class MockHandlerImpl<T> implements MockHandler<T> {

    private static final long serialVersionUID = -2917871070982574165L;
    private static final ThreadLocal<OngoingStubbingImpl<?>> currentSpyCall = new ThreadLocal<>();

    InvocationContainerImpl invocationContainer;

    MatchersBinder matchersBinder = new MatchersBinder();

    private final MockCreationSettings<T> mockSettings;

    public MockHandlerImpl(MockCreationSettings<T> mockSettings) {
        this.mockSettings = mockSettings;

        this.matchersBinder = new MatchersBinder();
        this.invocationContainer = new InvocationContainerImpl(mockSettings);
    }

    @Override
    public Object handle(Invocation invocation) throws Throwable {
        if (invocationContainer.hasAnswersForStubbing()) {
            // Bind answers supplied before the method invocation.
            InvocationMatcher invocationMatcher =
                    matchersBinder.bindMatchers(
                            mockingProgress().getArgumentMatcherStorage(), invocation);
            invocationContainer.setMethodForStubbing(invocationMatcher);
            return null;
        }
        VerificationMode verificationMode = mockingProgress().pullVerificationMode();

        // Answer-first stubbing, e.g. doReturn(value).when(deepStub.path()).method(),
        // evaluates the path while stubbing is already in progress.
        // Suspend unfinished-stubbing detection for intermediate deep-stub invocations.
        Location suspendedStubbing = null;
        boolean stubbingSuspended = false;
        boolean outerSpyCall = false;
        if (verificationMode == null
                && mockingProgress().isAwaitingStubbingTarget()
                && isDeepStubsAnswer(mockSettings.getDefaultAnswer())) {
            suspendedStubbing = mockingProgress().suspendStubbingInProgress();
            stubbingSuspended = true;
        }
        try {
            InvocationMatcher invocationMatcher =
                    matchersBinder.bindMatchers(
                            mockingProgress().getArgumentMatcherStorage(), invocation);
            mockingProgress().validateState();

            // if verificationMode is not null then someone is doing verify()
            if (verificationMode != null) {
                // We need to check if verification was started on the correct mock
                // - see VerifyingWithAnExtraCallToADifferentMockTest (bug 138)
                if (MockUtil.areSameMocks(
                        ((MockAwareVerificationMode) verificationMode).getMock(),
                        invocation.getMock())) {
                    VerificationDataImpl data =
                            new VerificationDataImpl(invocationContainer, invocationMatcher);
                    verificationMode.verify(data);
                    return null;
                } else {
                    // this means there is an invocation on a different mock. Re-adding verification
                    // mode
                    // - see VerifyingWithAnExtraCallToADifferentMockTest (bug 138)
                    mockingProgress().verificationStarted(verificationMode);
                }
            }

            // prepare invocation for stubbing
            invocationContainer.setInvocationForPotentialStubbing(invocationMatcher);
            OngoingStubbingImpl<T> ongoingStubbing =
                    new OngoingStubbingImpl<>(invocationContainer, invocationMatcher);
            mockingProgress().reportOngoingStubbing(ongoingStubbing);

            // look for existing answer for this invocation
            StubbedInvocationMatcher stubbing = invocationContainer.findAnswerFor(invocation);
            notifyStubbedAnswerLookup(
                    invocation,
                    stubbing,
                    invocationContainer.getStubbingsAscending(),
                    mockSettings);

            // Only when() can tell us whether this real call was part of stubbing.
            Answer<?> defaultAnswer = mockSettings.getDefaultAnswer();
            if (defaultAnswer == Answers.CALLS_REAL_METHODS) {
                OngoingStubbingImpl<?> outer = currentSpyCall.get();
                if (outer == null) {
                    currentSpyCall.set(ongoingStubbing);
                    outerSpyCall = true;
                } else if (outer.getMock() == invocation.getMock()) {
                    outer.recordNestedInvocation(invocation);
                }
            }

            if (stubbing != null) {
                stubbing.captureArgumentsFrom(invocation);

                try {
                    return stubbing.answer(invocation);
                } finally {
                    // Needed so that we correctly isolate stubbings in some scenarios
                    // see MockitoStubbedCallInAnswerTest or issue #1279
                    mockingProgress().reportOngoingStubbing(ongoingStubbing);
                }
            } else {
                try {
                    Object ret = defaultAnswer.answer(invocation);
                    DefaultAnswerValidator.validateReturnValueFor(invocation, ret);

                    return ret;
                } finally {
                    // Mockito uses it to redo setting invocation for potential stubbing in case of
                    // partial mocks / spies.
                    // Without it, the real method inside 'when' might have delegated to other self
                    // method and overwrite the intended stubbed method with a different one.
                    // This means we would be stubbing a wrong method.
                    // Typically this would led to runtime exception that validates return type with
                    // stubbed method signature.
                    invocationContainer.resetInvocationForPotentialStubbing(invocationMatcher);
                    mockingProgress().reportOngoingStubbing(ongoingStubbing);
                }
            }
        } catch (Throwable failure) {
            if (stubbingSuspended) {
                mockingProgress().reset();
                mockingProgress().resetOngoingStubbing();
                stubbingSuspended = false;
            }
            throw failure;
        } finally {
            if (outerSpyCall) {
                currentSpyCall.remove();
            }
            if (stubbingSuspended) {
                mockingProgress().resumeStubbingInProgress(suspendedStubbing);
            }
        }
    }

    private static boolean isDeepStubsAnswer(Answer<?> answer) {
        return answer instanceof ReturnsDeepStubs || answer == Answers.RETURNS_DEEP_STUBS;
    }

    @Override
    public MockCreationSettings<T> getMockSettings() {
        return mockSettings;
    }

    @Override
    public InvocationContainer getInvocationContainer() {
        return invocationContainer;
    }
}
