/*
 * Copyright (c) 2007 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockito.internal.stubbing.defaultanswers;

import static org.hamcrest.Matchers.is;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.mock;
import static org.mockitoutil.ClassLoaders.excludingClassLoader;
import static org.mockitoutil.ClassLoaders.inMemoryClassLoader;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Future;

import net.bytebuddy.ByteBuddy;
import net.bytebuddy.dynamic.ClassFileLocator;
import org.junit.Test;
import org.mockito.internal.invocation.InvocationBuilder;
import org.mockito.invocation.Invocation;
import org.mockitoutil.TestBase;

public class ReturnsEmptyValuesTest extends TestBase {

    private final ReturnsEmptyValues values = new ReturnsEmptyValues();

    @Test
    public void should_return_empty_collections_or_null_for_non_collections() {
        assertTrue(((Collection<?>) values.returnValueFor(Collection.class)).isEmpty());

        assertTrue(((Set<?>) values.returnValueFor(Set.class)).isEmpty());
        assertTrue(((SortedSet<?>) values.returnValueFor(SortedSet.class)).isEmpty());
        assertTrue(((HashSet<?>) values.returnValueFor(HashSet.class)).isEmpty());
        assertTrue(((TreeSet<?>) values.returnValueFor(TreeSet.class)).isEmpty());
        assertTrue(((LinkedHashSet<?>) values.returnValueFor(LinkedHashSet.class)).isEmpty());

        assertTrue(((List<?>) values.returnValueFor(List.class)).isEmpty());
        assertTrue(((ArrayList<?>) values.returnValueFor(ArrayList.class)).isEmpty());
        assertTrue(((LinkedList<?>) values.returnValueFor(LinkedList.class)).isEmpty());

        assertTrue(((Map<?, ?>) values.returnValueFor(Map.class)).isEmpty());
        assertTrue(((SortedMap<?, ?>) values.returnValueFor(SortedMap.class)).isEmpty());
        assertTrue(((HashMap<?, ?>) values.returnValueFor(HashMap.class)).isEmpty());
        assertTrue(((TreeMap<?, ?>) values.returnValueFor(TreeMap.class)).isEmpty());
        assertTrue(((LinkedHashMap<?, ?>) values.returnValueFor(LinkedHashMap.class)).isEmpty());

        assertNull(values.returnValueFor(String.class));
    }

    @Test
    public void should_return_empty_collections_matching_known_argument_types() {
        GenericCollections source = mock(GenericCollections.class, values);
        LinkedList<Integer> list = source.getCollection(new LinkedList<>());
        HashSet<Integer> set = source.getCollection(new HashSet<>());

        assertTrue(list.isEmpty());
        assertTrue(set.isEmpty());
    }

    @Test
    public void should_preserve_the_default_for_unknown_implementations() {
        GenericCollections source = mock(GenericCollections.class, values);
        List<Integer> custom = source.getCollection(new CustomList());
        List<Integer> immutable = source.getCollection(List.of(1));
        List<Integer> fixed = source.getCollection(Arrays.asList(1, 2));

        assertTrue(custom.isEmpty());
        assertTrue(immutable.isEmpty());
        assertTrue(fixed.isEmpty());
    }

    @Test
    public void should_preserve_the_default_for_null() {
        GenericCollections source = mock(GenericCollections.class, values);
        List<Integer> result = source.getCollection(null);

        assertTrue(result.isEmpty());
    }

    @Test
    public void should_use_the_shared_type_of_multiple_arguments() {
        GenericCollections source = mock(GenericCollections.class, values);
        ArrayList<Integer> first = new ArrayList<>();
        ArrayList<Integer> second = new ArrayList<>();

        assertTrue(source.choose(first, second).isEmpty());
        assertTrue(source.choose(null, second).isEmpty());
        assertTrue(source.choose(first, null).isEmpty());
    }

    @Test
    public void should_use_the_erased_default_for_conflicting_or_missing_argument_types() {
        GenericCollections source = mock(GenericCollections.class, values);
        List<Integer> a = new ArrayList<>();
        List<Integer> b = new LinkedList<>();

        assertEquals(LinkedList.class, source.choose(a, b).getClass());
        assertEquals(LinkedList.class, source.choose(b, a).getClass());
        assertEquals(LinkedList.class, source.choose(null, null).getClass());
    }

    @Test
    public void should_only_consider_the_return_type_variable() {
        GenericCollections source = mock(GenericCollections.class, values);
        HashSet<Integer> result = source.second(new ArrayList<>(), new HashSet<>());

        assertTrue(result.isEmpty());
    }

    @Test
    public void should_keep_the_existing_default_without_a_matching_parameter() {
        GenericCollections source = mock(GenericCollections.class, values);
        Collection<Integer> result = source.unrelated(new HashSet<>());

        assertEquals(LinkedList.class, result.getClass());
        assertTrue(result.isEmpty());
    }

    @Test
    public void should_still_return_fresh_empty_collections_for_parameterized_return_types() {
        GenericCollections source = mock(GenericCollections.class, values);
        Collection<Integer> first = source.elements();

        assertTrue(first.isEmpty());
        assertNotSame(first, source.elements());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void should_preserve_the_default_for_a_class_type_variable() {
        CollectionSource<Collection<Integer>> source = mock(CollectionSource.class, values);

        assertEquals(LinkedList.class, source.pick(new ArrayList<>()).getClass());
    }

    @Test
    public void should_use_the_erased_default_when_a_generic_parameter_type_is_missing()
            throws Exception {
        Class<?> source =
                excludingClassLoader()
                        .withCodeSourceUrlOf(GenericCollections.class)
                        .without(CustomList.class.getName())
                        .build()
                        .loadClass(GenericCollections.class.getName());
        Invocation invocation =
                new InvocationBuilder()
                        .method(source.getMethod("copy", Collection.class, List.class))
                        .args(new ArrayList<>(), List.of())
                        .toInvocation();

        assertEquals(LinkedList.class, values.answer(invocation).getClass());
    }

    @Test
    public void should_use_the_erased_default_when_a_generic_dependency_is_no_longer_generic()
            throws Exception {
        byte[] nonGenericBox =
                new ByteBuddy().subclass(Object.class).name(Box.class.getName()).make().getBytes();
        Class<?> source =
                inMemoryClassLoader()
                        .withParent(null)
                        .withClassDefinition(Box.class.getName(), nonGenericBox)
                        .withClassDefinition(
                                GenericCollections.class.getName(),
                                ClassFileLocator.ForClassLoader.read(GenericCollections.class))
                        .build()
                        .loadClass(GenericCollections.class.getName());
        Invocation invocation =
                new InvocationBuilder()
                        .method(source.getMethod("boxes", Collection.class, List.class))
                        .args(new ArrayList<>(), List.of())
                        .toInvocation();

        assertEquals(LinkedList.class, values.answer(invocation).getClass());
    }

    @Test
    public void should_not_infer_a_collection_default_without_a_collection_bound() {
        GenericCollections source = mock(GenericCollections.class, values);

        Iterable<?> result = source.iterable(new LinkedList<>());

        assertNull(source.identity(new ArrayList<>()));
        assertNull(source.identity(5));
        assertEquals(ArrayList.class, result.getClass());
    }

    @Test
    public void should_follow_type_variable_chains_without_treating_iterable_as_collection() {
        GenericCollections source = mock(GenericCollections.class, values);

        Iterable<?> collection = source.indirectCollection(new LinkedList<>());
        Iterable<?> iterable = source.indirectIterable(new LinkedList<>());

        assertEquals(LinkedList.class, collection.getClass());
        assertEquals(ArrayList.class, iterable.getClass());
    }

    static class Box<T> {}

    interface GenericCollections {
        <T extends Collection<?>> T boxes(T input, List<Box<String>> options);

        <T> T identity(T value);

        <T extends Iterable<?>> T iterable(T value);

        <E, U extends Iterable<E> & Collection<E>, V extends U, T extends V> T indirectCollection(
                T value);

        <U extends Iterable<?>, T extends U> T indirectIterable(T value);

        <T extends Collection<?>> T copy(T input, List<CustomList> options);

        <T extends Collection<E>, E> T getCollection(T collection);

        <T extends Collection<?>> T choose(T first, T second);

        <S extends Collection<?>, T extends Collection<?>> T second(S first, T second);

        <T extends Collection<?>> T unrelated(Collection<?> other);

        <E> Collection<E> elements();
    }

    interface CollectionSource<T extends Collection<?>> {
        T pick(T value);
    }

    static class CustomList extends ArrayList<Integer> {}

    @Test
    public void should_return_empty_iterable() throws Exception {
        assertFalse(((Iterable<?>) values.returnValueFor(Iterable.class)).iterator().hasNext());
    }

    @Test
    public void should_return_primitive() {
        assertEquals(false, values.returnValueFor(Boolean.TYPE));
        assertEquals((char) 0, values.returnValueFor(Character.TYPE));
        assertEquals((byte) 0, values.returnValueFor(Byte.TYPE));
        assertEquals((short) 0, values.returnValueFor(Short.TYPE));
        assertEquals(0, values.returnValueFor(Integer.TYPE));
        assertEquals(0L, values.returnValueFor(Long.TYPE));
        assertEquals(0F, values.returnValueFor(Float.TYPE));
        assertEquals(0D, values.returnValueFor(Double.TYPE));
    }

    @Test
    public void should_return_non_zero_for_compareTo_method() {
        //
        // given
        Date d = mock(Date.class);
        d.compareTo(new Date());
        Invocation compareTo = this.getLastInvocation();

        // when
        Object result = values.answer(compareTo);

        // then
        assertTrue(result != (Object) 0);
    }

    @SuppressWarnings("SelfComparison")
    @Test
    public void should_return_zero_if_mock_is_compared_to_itself() {
        // given
        Date d = mock(Date.class);
        d.compareTo(d);
        Invocation compareTo = this.getLastInvocation();

        // when
        Object result = values.answer(compareTo);

        // then
        assertEquals(0, result);
    }

    @Test
    public void should_return_empty_Optional() throws Exception {
        verify_empty_Optional_is_returned("java.util.stream.Stream", "java.util.Optional");
    }

    @Test
    public void should_return_empty_OptionalDouble() throws Exception {
        verify_empty_Optional_is_returned(
                "java.util.stream.DoubleStream", "java.util.OptionalDouble");
    }

    @Test
    public void should_return_empty_OptionalInt() throws Exception {
        verify_empty_Optional_is_returned("java.util.stream.IntStream", "java.util.OptionalInt");
    }

    @Test
    public void should_return_empty_OptionalLong() throws Exception {
        verify_empty_Optional_is_returned("java.util.stream.LongStream", "java.util.OptionalLong");
    }

    private void verify_empty_Optional_is_returned(String streamFqcn, String optionalFqcn)
            throws Exception {
        // given
        assumeThat("JDK 8+ required for Optional", isJavaVersionAtLeast(8), is(true));

        Class<?> streamType = Class.forName(streamFqcn);

        Object stream = mock(streamType);
        Object optional = streamType.getMethod("findAny").invoke(stream);
        assertNotNull(optional);
        assertFalse((Boolean) Class.forName(optionalFqcn).getMethod("isPresent").invoke(optional));

        Invocation findAny = this.getLastInvocation();

        // when
        Object result = values.answer(findAny);

        // then
        assertEquals(optional, result);
    }

    @Test
    public void should_return_empty_Stream() throws Exception {
        verify_empty_Stream_is_returned("java.util.stream.Stream");
    }

    @Test
    public void should_return_empty_DoubleStream() throws Exception {
        verify_empty_Stream_is_returned("java.util.stream.DoubleStream");
    }

    @Test
    public void should_return_empty_IntStream() throws Exception {
        verify_empty_Stream_is_returned("java.util.stream.IntStream");
    }

    @Test
    public void should_return_empty_LongStream() throws Exception {
        verify_empty_Stream_is_returned("java.util.stream.LongStream");
    }

    private void verify_empty_Stream_is_returned(String streamFqcn) throws Exception {
        // given
        assumeThat("JDK 8+ required for Stream", isJavaVersionAtLeast(8), is(true));

        Class<?> streamType = Class.forName(streamFqcn);

        // when
        Object stream = values.returnValueFor(streamType);
        long count = (Long) streamType.getMethod("count").invoke(stream);

        // then
        assertEquals("count of empty " + streamFqcn, 0L, count);
    }

    @Test
    public void should_return_empty_duration() throws Exception {
        // given
        assumeThat("JDK 8+ required for Duration", isJavaVersionAtLeast(8), is(true));
        final String fqcn = "java.time.Duration";
        Class<?> durationClass = Class.forName(fqcn);

        // when
        final Object duration = values.returnValueFor(durationClass);
        final int nano = (Integer) durationClass.getMethod("getNano").invoke(duration);
        final long seconds = (Long) durationClass.getMethod("getSeconds").invoke(duration);

        // then
        assertEquals("nano of empty " + fqcn, 0, nano);
        assertEquals("seconds of empty " + fqcn, 0L, seconds);
    }

    @Test
    public void should_return_empty_sequenced_collection() throws Exception {
        assumeThat("JDK 21+ required for SequencedCollection", isJavaVersionAtLeast(21), is(true));

        Class<?> sequencedCollectionClass = Class.forName("java.util.SequencedCollection");

        Object result = values.returnValueFor(sequencedCollectionClass);
        assertNotNull("SequencedCollection should return non-null value", result);
        assertTrue("Should return empty collection", ((Collection<?>) result).isEmpty());
        assertTrue("Should return ArrayList instance", result instanceof ArrayList);
    }

    @Test
    public void should_return_empty_sequenced_set() throws Exception {
        assumeThat("JDK 21+ required for SequencedSet", isJavaVersionAtLeast(21), is(true));

        Class<?> sequencedSetClass = Class.forName("java.util.SequencedSet");

        Object result = values.returnValueFor(sequencedSetClass);
        assertNotNull("SequencedSet should return non-null value", result);
        assertTrue("Should return empty set", ((Set<?>) result).isEmpty());
        assertTrue("Should return LinkedHashSet instance", result instanceof LinkedHashSet);
    }

    @Test
    public void should_return_empty_sequenced_map() throws Exception {
        assumeThat("JDK 21+ required for SequencedMap", isJavaVersionAtLeast(21), is(true));

        Class<?> sequencedMapClass = Class.forName("java.util.SequencedMap");

        Object result = values.returnValueFor(sequencedMapClass);
        assertNotNull("SequencedMap should return non-null value", result);
        assertTrue("Should return empty map", ((Map<?, ?>) result).isEmpty());
        assertTrue("Should return LinkedHashMap instance", result instanceof LinkedHashMap);
    }

    /**
     * Checks if the current Java version is at least the specified version.
     */
    private boolean isJavaVersionAtLeast(int majorVersion) {
        return Runtime.version().feature() >= majorVersion;
    }

    interface ReturnFuture {
        Future<String> f();
    }

    interface ReturnCompletableFuture {
        CompletableFuture<Void> v();
    }

    interface ReturnCompletionStage {
        CompletionStage<Integer> s();
    }

    @Test
    public void returnsCompletedFuture_forFuture() throws Exception {
        ReturnFuture m = mock(ReturnFuture.class);
        Future<String> fut = m.f();
        assertNotNull(fut);
        assertTrue(fut.isDone());
        assertNull(fut.get());
    }

    @Test
    public void returnsCompletedFuture_forCompletableFuture() {
        ReturnCompletableFuture m = mock(ReturnCompletableFuture.class);
        CompletableFuture<Void> fut = m.v();
        assertNotNull(fut);
        assertTrue(fut.isDone());
        assertDoesNotThrow(fut::join);
    }

    @Test
    public void returnsCompletedFuture_forCompletionStage() {
        ReturnCompletionStage m = mock(ReturnCompletionStage.class);
        CompletionStage<Integer> st = m.s();
        assertNotNull(st);
        assertTrue(st.toCompletableFuture().isDone());
        assertNull(st.toCompletableFuture().join());
    }
}
