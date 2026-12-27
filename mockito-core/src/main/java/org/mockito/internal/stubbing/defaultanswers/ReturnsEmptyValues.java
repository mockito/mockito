/*
 * Copyright (c) 2016 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockito.internal.stubbing.defaultanswers;

import static org.mockito.internal.util.ObjectMethodsGuru.isCompareToMethod;
import static org.mockito.internal.util.ObjectMethodsGuru.isToStringMethod;

import java.io.Serializable;
import java.lang.reflect.MalformedParameterizedTypeException;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.time.Duration;
import java.time.Period;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Future;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;

import org.mockito.internal.util.MockUtil;
import org.mockito.internal.util.Primitives;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.mock.MockName;
import org.mockito.stubbing.Answer;

/**
 * Default answer of every Mockito mock.
 * <ul>
 * <li>
 * Returns appropriate primitive for primitive-returning methods
 * </li>
 * <li>
 * Returns consistent values for primitive wrapper classes (e.g. int-returning method returns 0 <b>and</b> Integer-returning method returns 0, too)
 * </li>
 * <li>
 * Returns empty collection for collection-returning methods (works for most commonly used collection types)
 * </li>
 * <li>
 * For a collection type variable shared by a method's return type and a parameter,
 * returns a fresh empty collection of the matching argument type when supported.
 * Otherwise retains the default for the declared return type.
 * </li>
 * <li>
 * Returns empty sequenced collections for Java 21+ SequencedCollection, SequencedSet, and SequencedMap interfaces
 * </li>
 * <li>
 * Returns description of mock for toString() method
 * </li>
 * <li>
 * Returns zero if references are equals otherwise non-zero for Comparable#compareTo(T other) method (see issue 184)
 * </li>
 * <li>
 * Returns an {@code java.util.Optional#empty() empty Optional} for Optional. Similarly for primitive optional variants.
 * </li>
 * <li>
 * Returns an {@code java.util.stream.Stream#empty() empty Stream} for Stream. Similarly for primitive stream variants.
 * </li>
 * <li>
 * Returns an {@code java.time.Duration.ZERO zero Duration} for empty Duration and {@code java.time.Period.ZERO zero Period} for empty Period.
 * </li>
 * <li>
 * Returns null for everything else
 * </li>
 * </ul>
 */
public class ReturnsEmptyValues implements Answer<Object>, Serializable {

    private static final long serialVersionUID = 1998191268711234347L;

    /* (non-Javadoc)
     * @see org.mockito.stubbing.Answer#answer(org.mockito.invocation.InvocationOnMock)
     */
    @Override
    public Object answer(InvocationOnMock invocation) {
        if (isToStringMethod(invocation.getMethod())) {
            Object mock = invocation.getMock();
            MockName name = MockUtil.getMockName(mock);
            if (name.isDefault()) {
                return "Mock for "
                        + MockUtil.getMockSettings(mock).getTypeToMock().getSimpleName()
                        + ", hashCode: "
                        + mock.hashCode();
            } else {
                return name.toString();
            }
        } else if (isCompareToMethod(invocation.getMethod())) {
            // see issue 184.
            // mocks by default should return 0 if references are the same, otherwise some other
            // value because they are not the same. Hence we return 1 (anything but 0 is good).
            // Only for compareTo() method by the Comparable interface
            return invocation.getMock() == invocation.getArgument(0) ? 0 : 1;
        }

        Method method = invocation.getMethod();
        Class<?> returnType = method.getReturnType();
        if (method.getParameterCount() > 0 && !returnType.isPrimitive()) {
            Object empty = emptyCollectionForArgument(method, invocation.getRawArguments());
            if (empty != null) {
                return empty;
            }
        }
        return returnValueFor(returnType);
    }

    private static boolean hasCollectionArgument(Object[] arguments) {
        for (Object argument : arguments) {
            if (argument instanceof Collection<?>) {
                return true;
            }
        }
        return false;
    }

    // For <T extends Collection<?>> T copy(T input), a default for the erased bound
    // can fail the caller's cast. Only use an argument type when all candidates agree.
    private Object emptyCollectionForArgument(Method method, Object[] arguments) {
        if (!hasCollectionArgument(arguments)) {
            return null;
        }
        Type variable;
        Type[] parameters;
        try {
            variable = method.getGenericReturnType();
            if (!(variable instanceof TypeVariable<?>)
                    || !method.equals(((TypeVariable<?>) variable).getGenericDeclaration())
                    || !hasCollectionBound(method, (TypeVariable<?>) variable)) {
                return null;
            }
            parameters = method.getGenericParameterTypes();
        } catch (TypeNotPresentException | MalformedParameterizedTypeException ignored) {
            // A generic dependency may be missing or have changed its type parameters.
            return null;
        }
        Class<?> candidate = null;
        for (int i = 0; i < parameters.length; i++) {
            if (!variable.equals(parameters[i]) || arguments[i] == null) {
                continue;
            }
            Class<?> actual = arguments[i].getClass();
            if (candidate != null && candidate != actual) {
                return null;
            }
            candidate = actual;
        }
        return candidate == null ? null : returnValueFor(candidate);
    }

    // In <T extends Iterable<E> & Collection<E>>, erasure only exposes Iterable.
    private static boolean hasCollectionBound(Method method, TypeVariable<?> variable) {
        return Collection.class.isAssignableFrom(method.getReturnType())
                || hasCollectionBound(variable, new HashSet<>());
    }

    private static boolean hasCollectionBound(
            TypeVariable<?> variable, Set<TypeVariable<?>> visited) {
        if (!visited.add(variable)) {
            return false;
        }
        for (Type bound : variable.getBounds()) {
            if (bound instanceof TypeVariable<?>
                    && hasCollectionBound((TypeVariable<?>) bound, visited)) {
                return true;
            }
            Type raw =
                    bound instanceof ParameterizedType
                            ? ((ParameterizedType) bound).getRawType()
                            : bound;
            if (raw instanceof Class<?> && Collection.class.isAssignableFrom((Class<?>) raw)) {
                return true;
            }
        }
        return false;
    }

    Object returnValueFor(Class<?> type) {
        Object sequencedCollection = returnValueForSequencedCollection(type);

        if (sequencedCollection != null) {
            return sequencedCollection;
        }

        if (Primitives.isPrimitiveOrWrapper(type)) {
            return Primitives.defaultValue(type);
            // new instances are used instead of Collections.emptyList(), etc.
            // to avoid UnsupportedOperationException if code under test modifies returned
            // collection
        } else if (type == Iterable.class) {
            return new ArrayList<>(0);
        } else if (type == Collection.class) {
            return new LinkedList<>();
        } else if (type == Set.class) {
            return new HashSet<>();
        } else if (type == HashSet.class) {
            return new HashSet<>();
        } else if (type == SortedSet.class) {
            return new TreeSet<>();
        } else if (type == TreeSet.class) {
            return new TreeSet<>();
        } else if (type == LinkedHashSet.class) {
            return new LinkedHashSet<>();
        } else if (type == List.class) {
            return new LinkedList<>();
        } else if (type == LinkedList.class) {
            return new LinkedList<>();
        } else if (type == ArrayList.class) {
            return new ArrayList<>();
        } else if (type == Map.class) {
            return new HashMap<>();
        } else if (type == HashMap.class) {
            return new HashMap<>();
        } else if (type == SortedMap.class) {
            return new TreeMap<>();
        } else if (type == TreeMap.class) {
            return new TreeMap<>();
        } else if (type == LinkedHashMap.class) {
            return new LinkedHashMap<>();
        } else if (type == Stream.class) {
            return Stream.empty();
        } else if (type == DoubleStream.class) {
            return DoubleStream.empty();
        } else if (type == IntStream.class) {
            return IntStream.empty();
        } else if (type == LongStream.class) {
            return LongStream.empty();
        } else if (type == Duration.class) {
            return Duration.ZERO;
        } else if (type == Period.class) {
            return Period.ZERO;
        } else if (type == CompletableFuture.class
                || type == CompletionStage.class
                || type == Future.class) {
            return CompletableFuture.completedFuture(null);
        }

        // Let's not care about the rest of collections.

        return returnCommonEmptyValueFor(type);
    }

    private Object returnValueForSequencedCollection(Class<?> type) {
        String typeName = type.getName();

        if (Objects.equals("java.util.SequencedCollection", typeName)) {
            return new ArrayList<>();
        } else if (Objects.equals("java.util.SequencedSet", typeName)) {
            return new LinkedHashSet<>();
        } else if (Objects.equals("java.util.SequencedMap", typeName)) {
            return new LinkedHashMap<>();
        }

        return null;
    }

    /**
     * Returns empty values for common known types, shared between {@link ReturnsEmptyValues} and {@link ReturnsDeepStubs}.
     *
     * @param type the type to check
     * @return the empty value, or {@code null}
     */
    static Object returnCommonEmptyValueFor(Class<?> type) {
        if (type == Optional.class) {
            return Optional.empty();
        } else if (type == OptionalDouble.class) {
            return OptionalDouble.empty();
        } else if (type == OptionalInt.class) {
            return OptionalInt.empty();
        } else if (type == OptionalLong.class) {
            return OptionalLong.empty();
        }
        return null;
    }
}
