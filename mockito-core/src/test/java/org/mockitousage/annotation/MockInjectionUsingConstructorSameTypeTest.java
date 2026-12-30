/*
 * Copyright (c) 2026 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockitousage.annotation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.MockitoAnnotations.openMocks;

import org.junit.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

public class MockInjectionUsingConstructorSameTypeTest {

    @Mock private Client clientA;
    @Mock private Client clientB;
    @InjectMocks private Dao dao;

    @Test
    public void
            should_inject_distinct_mocks_when_constructor_has_multiple_arguments_of_the_same_type() {
        openMocks(this);

        assertThat(dao.clientA).isNotSameAs(dao.clientB);
        assertThat(dao.clientA).isIn(clientA, clientB);
        assertThat(dao.clientB).isIn(clientA, clientB);
    }

    static class Client {}

    static class Dao {
        final Client clientA;
        final Client clientB;

        Dao(Client clientA, Client clientB) {
            this.clientA = clientA;
            this.clientB = clientB;
        }
    }
}
