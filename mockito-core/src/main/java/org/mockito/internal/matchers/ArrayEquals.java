/*
 * Copyright (c) 2007 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockito.internal.matchers;

import java.lang.reflect.Array;
import java.util.AbstractMap.SimpleImmutableEntry;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

import org.mockito.internal.matchers.text.ValuePrinter;

public class ArrayEquals extends Equals {

    public ArrayEquals(Object wanted) {
        super(wanted);
    }

    @Override
    public boolean matches(Object actual) {
        Object wanted = getWanted();
        if (wanted == null || actual == null) {
            return super.matches(actual);
        } else if (wanted instanceof boolean[] && actual instanceof boolean[]) {
            return Arrays.equals((boolean[]) wanted, (boolean[]) actual);
        } else if (wanted instanceof byte[] && actual instanceof byte[]) {
            return Arrays.equals((byte[]) wanted, (byte[]) actual);
        } else if (wanted instanceof char[] && actual instanceof char[]) {
            return Arrays.equals((char[]) wanted, (char[]) actual);
        } else if (wanted instanceof double[] && actual instanceof double[]) {
            return Arrays.equals((double[]) wanted, (double[]) actual);
        } else if (wanted instanceof float[] && actual instanceof float[]) {
            return Arrays.equals((float[]) wanted, (float[]) actual);
        } else if (wanted instanceof int[] && actual instanceof int[]) {
            return Arrays.equals((int[]) wanted, (int[]) actual);
        } else if (wanted instanceof long[] && actual instanceof long[]) {
            return Arrays.equals((long[]) wanted, (long[]) actual);
        } else if (wanted instanceof short[] && actual instanceof short[]) {
            return Arrays.equals((short[]) wanted, (short[]) actual);
        } else if (wanted instanceof Object[] && actual instanceof Object[]) {
            return matchesObjectArrays((Object[]) wanted, (Object[]) actual);
        }
        return false;
    }

    private static boolean matchesObjectArrays(Object[] wanted, Object[] actual) {
        if (wanted == actual) {
            return true;
        }
        if (wanted.length != actual.length) {
            return false;
        }

        ArrayComparison parent = null;
        int index = 0;
        Set<Object[]> activeWanted = null;
        Set<Object[]> activeActual = null;
        // Arrays use identity for equals and hashCode, so each entry identifies one pair.
        Set<SimpleImmutableEntry<Object[], Object[]>> matched = null;

        while (true) {
            if (index == wanted.length) {
                if (parent == null) {
                    return true;
                }
                activeWanted.remove(wanted);
                activeActual.remove(actual);
                matched.add(new SimpleImmutableEntry<>(wanted, actual));
                wanted = parent.wanted;
                actual = parent.actual;
                index = parent.index;
                parent = parent.previous;
                continue;
            }

            Object wantedElement = wanted[index];
            Object actualElement = actual[index];
            index++;
            if (wantedElement == actualElement) {
                continue;
            }
            if (wantedElement instanceof Object[] && actualElement instanceof Object[]) {
                Object[] wantedArray = (Object[]) wantedElement;
                Object[] actualArray = (Object[]) actualElement;
                if (activeWanted == null) {
                    activeWanted = new HashSet<>();
                    activeActual = new HashSet<>();
                    matched = new HashSet<>();
                    activeWanted.add(wanted);
                    activeActual.add(actual);
                }
                // Distinct cycles do not match. Shared references were accepted above.
                if (wantedArray.length != actualArray.length
                        || activeWanted.contains(wantedArray)
                        || activeActual.contains(actualArray)) {
                    return false;
                }
                if (!matched.contains(new SimpleImmutableEntry<>(wantedArray, actualArray))) {
                    activeWanted.add(wantedArray);
                    activeActual.add(actualArray);
                    parent = new ArrayComparison(wanted, actual, index, parent);
                    wanted = wantedArray;
                    actual = actualArray;
                    index = 0;
                }
            } else if (!Objects.deepEquals(wantedElement, actualElement)) {
                return false;
            }
        }
    }

    private static final class ArrayComparison {
        private final Object[] wanted;
        private final Object[] actual;
        private final int index;
        private final ArrayComparison previous;

        private ArrayComparison(
                Object[] wanted, Object[] actual, int index, ArrayComparison previous) {
            this.wanted = wanted;
            this.actual = actual;
            this.index = index;
            this.previous = previous;
        }
    }

    @Override
    public String toString() {
        if (getWanted() != null && getWanted().getClass().isArray()) {
            return printArray(createObjectArray(getWanted()));
        } else {
            return super.toString();
        }
    }

    private String printArray(Object[] array) {
        return ValuePrinter.printValues("[", ", ", "]", Arrays.stream(array).iterator());
    }

    public static Object[] createObjectArray(Object array) {
        if (array instanceof Object[]) {
            return (Object[]) array;
        }
        Object[] result = new Object[Array.getLength(array)];
        for (int i = 0; i < Array.getLength(array); i++) {
            result[i] = Array.get(array, i);
        }
        return result;
    }
}
