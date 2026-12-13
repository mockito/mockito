/*
 * Copyright (c) 2007 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockito.internal.verification;

import java.util.List;
import java.util.Set;

import org.mockito.invocation.Invocation;

public interface RegisteredInvocations {

    void add(Invocation invocation);

    void remove(Invocation target, Set<Invocation> nestedInvocations);

    List<Invocation> getAll();

    void clear();

    boolean isEmpty();
}
