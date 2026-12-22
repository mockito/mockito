/*
 * Copyright (c) 2017 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockitousage.bugs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.withSettings;
import static org.mockitoutil.ClassLoaders.excludingClassLoader;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedList;
import java.util.List;

import org.junit.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.MockMakers;
import org.mockitoutil.TestBase;

/**
 * Regression tests for generic collection return types (issue #1174).
 */
public class GenericsMockitoAnnotationsTest extends TestBase {

    @Mock private TestCollectionSourceProvider testCollectionSourceProvider;

    @Test
    public void should_stub_a_method_returning_its_collection_type_variable() {
        ArrayList<Integer> expected = new ArrayList<>();
        given(testCollectionSourceProvider.getCollection(new ArrayList<Integer>()))
                .willReturn(expected);

        assertSame(expected, testCollectionSourceProvider.getCollection(new ArrayList<Integer>()));
    }

    @Test
    public void should_return_a_fresh_mutable_empty_collection_for_an_inferred_type() {
        var input = new ArrayList<>(List.of(1));
        var result = testCollectionSourceProvider.getCollection(input);

        assertTrue(result.isEmpty());
        result.add(2);
        assertTrue(testCollectionSourceProvider.getCollection(input).isEmpty());
        assertEquals(List.of(1), input);
    }

    @Test
    public void should_allow_a_matcher_with_a_null_placeholder() {
        List<Integer> expected = new ArrayList<>();
        given(testCollectionSourceProvider.getCollection(ArgumentMatchers.<List<Integer>>any()))
                .willReturn(expected);

        assertSame(expected, testCollectionSourceProvider.getCollection(new ArrayList<Integer>()));
    }

    @Test
    public void should_support_a_concrete_matcher_when_stubbing_before_the_invocation() {
        ArrayList<Integer> expected = new ArrayList<>();
        willReturn(expected)
                .given(testCollectionSourceProvider)
                .getCollection(ArgumentMatchers.<ArrayList<Integer>>any());

        assertSame(expected, testCollectionSourceProvider.getCollection(new ArrayList<Integer>()));
    }

    @Test
    public void should_allow_a_matcher_with_an_empty_list_placeholder() {
        List<Integer> expected = new LinkedList<>();
        given(testCollectionSourceProvider.getCollection(ArgumentMatchers.<Integer>anyList()))
                .willReturn(expected);

        assertSame(expected, testCollectionSourceProvider.getCollection(new LinkedList<Integer>()));
    }

    @Test
    public void should_support_stubbing_before_the_invocation() {
        ArrayList<Integer> expected = new ArrayList<>();
        willReturn(expected)
                .given(testCollectionSourceProvider)
                .getCollection(new ArrayList<Integer>());

        assertSame(expected, testCollectionSourceProvider.getCollection(new ArrayList<Integer>()));
    }

    @Test
    public void should_return_an_empty_list_when_the_element_type_is_missing() throws Exception {
        Class<?> service =
                excludingClassLoader()
                        .withCodeSourceUrlOf(Service.class)
                        .without(OptionalModel.class.getName())
                        .build()
                        .loadClass(Service.class.getName());
        Object proxy = mock(service, withSettings().name("service").mockMaker(MockMakers.PROXY));

        List<?> result = (List<?>) service.getMethod("findAll").invoke(proxy);

        assertTrue(result.isEmpty());
    }

    public interface Service {
        List<OptionalModel> findAll();
    }

    static class OptionalModel {}

    @Test
    public void should_match_the_argument_when_collection_is_a_secondary_bound() {
        LinkedList<Integer> result =
                testCollectionSourceProvider.getIntersection(new LinkedList<Integer>());

        assertTrue(result.isEmpty());
    }

    @Test
    public void should_match_the_argument_when_collection_is_an_indirect_bound() {
        LinkedList<Integer> result =
                testCollectionSourceProvider.getIndirectIntersection(new LinkedList<Integer>());

        assertTrue(result.isEmpty());
    }

    static class TestCollectionSourceProvider {
        <E, U extends Iterable<E> & Collection<E>, T extends U> T getIndirectIntersection(
                T collection) {
            return collection;
        }

        <E, T extends Iterable<E> & Collection<E>> T getIntersection(T collection) {
            return collection;
        }

        <T extends Collection<E>, E> T getCollection(T collection) {
            return collection;
        }
    }
}
