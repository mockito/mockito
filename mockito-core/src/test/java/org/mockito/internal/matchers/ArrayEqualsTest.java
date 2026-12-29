/*
 * Copyright (c) 2026 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockito.internal.matchers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ArrayEqualsTest {
    @Test
    public void matches_nested_arrays_by_content() {
        ArrayEquals matcher =
                new ArrayEquals(new Object[] {new int[][] {{1, 2}, null}, new String[] {"value"}});

        assertTrue(
                matcher.matches(new Object[] {new int[][] {{1, 2}, null}, new String[] {"value"}}));
        assertFalse(
                matcher.matches(new Object[] {new int[][] {{1, 3}, null}, new String[] {"value"}}));
        assertFalse(
                matcher.matches(new Object[] {new int[][] {{1, 2}, {}}, new String[] {"value"}}));
    }

    @Test
    public void does_not_match_nested_primitive_arrays_with_different_types() {
        ArrayEquals matcher = new ArrayEquals(new Object[] {new int[] {1}});

        assertFalse(matcher.matches(new Object[] {new long[] {1}}));
        assertFalse(matcher.matches(new Object[] {new Integer[] {1}}));
    }

    @Test
    public void matches_a_shared_subarray_at_each_position() {
        Object[] shared = {new int[] {1}};
        ArrayEquals matcher = new ArrayEquals(new Object[] {shared, shared});
        Object[] actual = {new Object[] {new int[] {1}}, new Object[] {new int[] {1}}};

        assertTrue(matcher.matches(actual));
    }

    @Test
    public void compares_shared_subarrays_only_once_per_pair() {
        Leaf leaf = new Leaf();
        Object[] wanted = {leaf};
        Object[] firstActual = {new Leaf()};
        Object[] secondActual = {new Leaf()};
        for (int i = 0; i < 8; i++) {
            wanted = new Object[] {wanted, wanted};
            Object[] firstChild = firstActual;
            Object[] secondChild = secondActual;
            firstActual = new Object[] {firstChild, secondChild};
            secondActual = new Object[] {firstChild, secondChild};
        }

        assertTrue(new ArrayEquals(wanted).matches(firstActual));
        assertEquals(2, leaf.comparisons);
    }

    @Test
    public void matches_shared_cycles_but_rejects_distinct_self_references() {
        Object[] first = new Object[1];
        first[0] = first;
        Object[] second = new Object[1];
        second[0] = second;
        ArrayEquals matcher = new ArrayEquals(new Object[] {first});

        assertTrue(matcher.matches(new Object[] {first}));
        assertFalse(matcher.matches(new Object[] {second}));
    }

    private static final class Leaf {
        private int comparisons;

        @Override
        public boolean equals(Object other) {
            comparisons++;
            return other instanceof Leaf;
        }

        @Override
        public int hashCode() {
            return 0;
        }
    }
}
