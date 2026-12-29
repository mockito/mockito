/*
 * Copyright (c) 2026 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockitousage.matchers;

import static org.junit.Assert.assertEquals;
import static org.mockito.AdditionalMatchers.aryEq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.Test;

public class NestedArrayMatchersTest {
    private final Board board = mock(Board.class);

    @Test
    public void stubs_equal_nested_array_arguments() {
        when(board.score(new int[][] {{1, 2}, {3, 4}})).thenReturn(10);

        assertEquals(10, board.score(new int[][] {{1, 2}, {3, 4}}));
        assertEquals(0, board.score(new int[][] {{1, 2}, {3, 5}}));
    }

    @Test
    public void verifies_equal_nested_array_arguments() {
        board.score(new int[][] {{1, 2}, {3, 4}});

        verify(board).score(new int[][] {{1, 2}, {3, 4}});
    }

    @Test
    public void ary_eq_matches_nested_arrays_by_content() {
        when(board.score(aryEq(new int[][] {{1, 2}, null}))).thenReturn(10);

        assertEquals(10, board.score(new int[][] {{1, 2}, null}));
        assertEquals(0, board.score(new int[][] {{1, 2}, {}}));
    }

    @Test
    public void stubs_deeply_nested_array_arguments() {
        Object[] wanted = {1};
        Object[] actual = {1};
        for (int i = 0; i < 20_000; i++) {
            wanted = new Object[] {wanted};
            actual = new Object[] {actual};
        }
        when(board.scoreObjects(wanted)).thenReturn(10);

        assertEquals(10, board.scoreObjects(actual));
    }

    interface Board {
        int score(int[][] cells);

        int scoreObjects(Object[] cells);
    }
}
