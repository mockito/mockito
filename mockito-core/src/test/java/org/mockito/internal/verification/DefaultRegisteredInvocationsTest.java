/*
 * Copyright (c) 2007 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockito.internal.verification;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

import org.junit.Before;
import org.junit.Test;
import org.mockito.internal.invocation.InvocationBuilder;
import org.mockito.invocation.Invocation;
import org.mockitoutil.TestBase;

public class DefaultRegisteredInvocationsTest extends TestBase {

    private DefaultRegisteredInvocations invocations;

    @Before
    public void setup() {
        invocations = new DefaultRegisteredInvocations();
    }

    @Test
    public void should_keep_equal_invocations_interleaved_with_stubbing() {
        InvocationBuilder builder = new InvocationBuilder();
        Invocation target = builder.toInvocation();
        Invocation other = builder.toInvocation();
        Invocation nested = builder.toInvocation();
        invocations.add(target);
        invocations.add(other);
        invocations.add(nested);

        Set<Invocation> selfCalls = Collections.newSetFromMap(new IdentityHashMap<>());
        selfCalls.add(nested);
        invocations.remove(target, selfCalls);

        assertEquals(1, invocations.getAll().size());
        assertSame(other, invocations.getAll().get(0));
    }

    @Test
    public void should_not_return_to_string_method() throws Exception {
        Invocation toString = new InvocationBuilder().method("toString").toInvocation();
        Invocation simpleMethod = new InvocationBuilder().simpleMethod().toInvocation();

        invocations.add(toString);
        invocations.add(simpleMethod);

        assertTrue(invocations.getAll().contains(simpleMethod));
        assertFalse(invocations.getAll().contains(toString));
    }
}
