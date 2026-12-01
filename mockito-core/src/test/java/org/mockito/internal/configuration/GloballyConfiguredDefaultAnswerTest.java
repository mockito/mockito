/*
 * Copyright (c) 2007 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockito.internal.configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.Assert.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.MockitoAnnotations;
import org.mockito.exceptions.verification.SmartNullPointerException;

/**
 * The default answer of every mock that is not stubbed can be configured project-wide by
 * providing a class named {@code org.mockito.configuration.MockitoConfiguration} implementing
 * {@link org.mockito.configuration.IMockitoConfiguration}, see
 * {@link org.mockito.Mockito#RETURNS_DEFAULTS}. These tests pin that the globally configured
 * default answer is honored by mocks created programmatically and by mocks annotated with
 * {@link Mock @Mock}.
 */
public class GloballyConfiguredDefaultAnswerTest {

    public interface Foo {
        Foo bar();
    }

    @Mock private Foo annotatedMock;

    private AutoCloseable openMocks;

    @Before
    public void openAnnotatedMocks() {
        openMocks = MockitoAnnotations.openMocks(this);
    }

    @After
    public void restoreConfiguration() throws Exception {
        if (openMocks != null) {
            openMocks.close();
        }
        ConfigurationAccess.getConfig().overrideDefaultAnswer(null);
    }

    @Test
    public void plain_mocks_honor_globally_configured_default_answer() {
        ConfigurationAccess.getConfig().overrideDefaultAnswer(Mockito.RETURNS_SMART_NULLS);

        Foo mock = mock(Foo.class);
        Object unStubbed = mock.bar();

        assertThat(unStubbed).isNotNull();
        assertThatThrownBy(() -> ((Foo) unStubbed).bar())
                .isInstanceOf(SmartNullPointerException.class);
    }

    @Test
    public void mocks_annotated_with_Mock_honor_globally_configured_default_answer() {
        ConfigurationAccess.getConfig().overrideDefaultAnswer(Mockito.RETURNS_SMART_NULLS);

        Foo unStubbed = annotatedMock.bar();

        assertThat(unStubbed).isNotNull();
        assertThatThrownBy(() -> unStubbed.bar())
                .isInstanceOf(SmartNullPointerException.class);
    }

    @Test
    public void explicit_stubbing_wins_over_globally_configured_default_answer() {
        ConfigurationAccess.getConfig().overrideDefaultAnswer(Mockito.RETURNS_SMART_NULLS);

        Foo mock = mock(Foo.class);
        Foo stubbedResult = mock(Foo.class);
        when(mock.bar()).thenReturn(stubbedResult);

        assertSame(stubbedResult, mock.bar());
    }
}
