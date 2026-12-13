/*
 * Copyright (c) 2007 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockito.internal.stubbing;

import static org.mockito.internal.exceptions.Reporter.incorrectUseOfApi;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import org.mockito.invocation.Invocation;
import org.mockito.invocation.MatchableInvocation;
import org.mockito.quality.Strictness;
import org.mockito.stubbing.Answer;
import org.mockito.stubbing.OngoingStubbing;

public class OngoingStubbingImpl<T> extends BaseStubbing<T> {

    private final InvocationContainerImpl invocationContainer;
    private final MatchableInvocation target;
    private Set<Invocation> nestedInvocations = Collections.emptySet();
    private Strictness strictness;

    public OngoingStubbingImpl(
            InvocationContainerImpl invocationContainer, MatchableInvocation target) {
        super(target.getInvocation().getMock());
        this.invocationContainer = invocationContainer;
        this.target = target;
    }

    public void recordNestedInvocation(Invocation invocation) {
        if (nestedInvocations.isEmpty()) {
            // Equal calls from another thread must remain available for verification.
            nestedInvocations = Collections.newSetFromMap(new IdentityHashMap<>(2));
        }
        nestedInvocations.add(invocation);
    }

    @Override
    public OngoingStubbing<T> thenAnswer(Answer<?> answer) {
        if (!invocationContainer.hasInvocationForPotentialStubbing()) {
            throw incorrectUseOfApi();
        }

        invocationContainer.addAnswer(answer, strictness, target, nestedInvocations);
        return new ConsecutiveStubbing<T>(invocationContainer);
    }

    public List<Invocation> getRegisteredInvocations() {
        // TODO interface for tests
        return invocationContainer.getInvocations();
    }

    public void setStrictness(Strictness strictness) {
        this.strictness = strictness;
    }
}
