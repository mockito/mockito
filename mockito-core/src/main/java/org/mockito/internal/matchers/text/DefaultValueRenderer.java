/*
 * Copyright (c) 2026 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockito.internal.matchers.text;

import static java.util.Comparator.comparing;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Iterator;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.mockito.internal.configuration.plugins.Plugins;
import org.mockito.plugins.MemberAccessor;
import org.mockito.plugins.ValueRenderer;

/**
 * Prints a Java object value in a way humans can read it neatly.
 * Inspired on hamcrest. Used for printing arguments in verification errors.
 */
public class DefaultValueRenderer implements ValueRenderer {

    static final DefaultValueRenderer INSTANCE = new DefaultValueRenderer();

    private DefaultValueRenderer() {}

    @Override
    public int getPluginPriority() {
        return Integer.MIN_VALUE;
    }

    /**
     * Prints given value so that it is neatly readable by humans.
     * Handles explosive {@code toString()} implementations.
     * Will always return a non-null string, so can be used as a backstop for the plugin chain.
     */
    @Override
    public @NonNull String print(@Nullable final Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof String) {
            return '"' + value.toString() + '"';
        }
        if (value instanceof Character) {
            return printChar((Character) value);
        }
        if (value instanceof Long) {
            return value + "L";
        }
        if (value instanceof Double) {
            return value + "d";
        }
        if (value instanceof Float) {
            return value + "f";
        }
        if (value instanceof Short) {
            return "(short) " + value;
        }
        if (value instanceof Byte) {
            return String.format("(byte) 0x%02X", (Byte) value);
        }
        if (value instanceof Map) {
            return printMap((Map<?, ?>) value);
        }
        if (value.getClass().isArray()) {
            return ValuePrinter.printValues(
                    "[",
                    ", ",
                    "]",
                    new Iterator<Object>() {
                        private int currentIndex = 0;

                        @Override
                        public boolean hasNext() {
                            return currentIndex < Array.getLength(value);
                        }

                        public Object next() {
                            return Array.get(value, currentIndex++);
                        }

                        public void remove() {
                            throw new UnsupportedOperationException(
                                    "cannot remove items from an array");
                        }
                    });
        }
        if (value instanceof FormattedText) {
            return (((FormattedText) value).getText());
        }

        return descriptionOf(value);
    }

    private static String printMap(Map<?, ?> map) {
        StringBuilder result = new StringBuilder();
        Iterator<? extends Map.Entry<?, ?>> iterator = map.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<?, ?> entry = iterator.next();
            result.append(ValuePrinter.print(entry.getKey()))
                    .append(" = ")
                    .append(ValuePrinter.print(entry.getValue()));
            if (iterator.hasNext()) {
                result.append(", ");
            }
        }
        return "{" + result + "}";
    }

    private static String printChar(char value) {
        StringBuilder sb = new StringBuilder();
        sb.append('\'');
        switch (value) {
            case '"':
                sb.append("\\\"");
                break;
            case '\n':
                sb.append("\\n");
                break;
            case '\r':
                sb.append("\\r");
                break;
            case '\t':
                sb.append("\\t");
                break;
            default:
                sb.append(value);
        }
        sb.append('\'');
        return sb.toString();
    }

    private static final int MAX_FIELD_VALUE_LENGTH = 100;

    /**
     * Return string representation of given object.
     * If 'value' has its own {@code toString()} method, it's called.
     * If 'value' does not declare its own {@code toString()} then {@code Object.toString()} is useless for a
     * human-readable diff, so fields are printed reflectively instead.
     *
     * @param value any java object
     * @return String representation of this object (non-nullable)
     */
    private static String descriptionOf(Object value) {
        try {
            if (!declaresOwnToString(value.getClass())) {
                return reflectiveToString(value);
            }
            return String.valueOf(value);
        } catch (RuntimeException e) {
            return value.getClass().getName() + "@" + Integer.toHexString(value.hashCode());
        }
    }

    private static boolean declaresOwnToString(Class<?> type) {
        try {
            return type.getMethod("toString").getDeclaringClass() != Object.class;
        } catch (NoSuchMethodException neverHappensBecauseObjectDeclaresToString) {
            return false;
        }
    }

    private static String reflectiveToString(Object value) {
        MemberAccessor accessor = Plugins.getMemberAccessor();
        StringBuilder result = new StringBuilder(value.getClass().getSimpleName()).append('[');
        boolean first = true;
        for (Class<?> type = value.getClass();
                type != null && type != Object.class;
                type = type.getSuperclass()) {
            for (Field field : fields(type)) {
                if (!first) {
                    result.append(", ");
                }
                first = false;
                result.append(field.getName())
                        .append('=')
                        .append(fieldValue(accessor, field, value));
            }
        }
        return result.append(']').toString();
    }

    /**
     * Sorts fields by name - this guarantees the same output every time, thus avoiding flaky tests.
     */
    private static Iterable<Field> fields(Class<?> type) {
        return Arrays.stream(type.getDeclaredFields())
                .filter(field -> !Modifier.isStatic(field.getModifiers()))
                .filter(field -> !field.isSynthetic())
                .sorted(comparing(Field::getName))
                .collect(Collectors.toList());
    }

    private static String fieldValue(MemberAccessor accessor, Field field, Object target) {
        try {
            return truncate(printFieldValue(accessor.get(field, target)));
        } catch (RuntimeException | IllegalAccessException fieldNotReadable) {
            return "<unavailable>";
        }
    }

    /**
     * An array's own {@code toString()} is its type and identity hash, which tells a reader nothing
     * about the values being compared, so an array field is printed element by element, the way an
     * array argument is printed at the top level of a message.
     *
     * <p>A field of any other type keeps its own {@code toString()}, so that printing one object
     * never walks a graph of them.
     */
    private static String printFieldValue(Object value) {
        return value != null && value.getClass().isArray()
                ? printArrayValue(value)
                : String.valueOf(value);
    }

    /**
     * Prints the elements of an array field, and stops as soon as there is more text than {@link
     * #truncate(String)} keeps, so that printing a long array costs no more than printing a short
     * one.
     */
    private static String printArrayValue(Object array) {
        int length = Array.getLength(array);
        StringBuilder text = new StringBuilder("[");
        for (int i = 0; i < length && text.length() <= MAX_FIELD_VALUE_LENGTH; i++) {
            if (i > 0) {
                text.append(", ");
            }
            text.append(printElement(Array.get(array, i)));
        }
        return text.append(']').toString();
    }

    /**
     * Prints one element of an array field, keeping the same single step away from the printed
     * object that a field of any other type takes: an element that is itself an array, or whose
     * class leaves {@code toString()} to {@code Object}, is left at its own {@code toString()}
     * rather than walked into. Nesting therefore costs nothing, so neither an array that holds
     * itself nor one nested thousands of levels deep can exhaust the stack while a message is being
     * formatted.
     *
     * <p>A map is left at its own {@code toString()} for the same reason, even though it declares
     * one: {@link #printMap(Map)} prints each value through {@link ValuePrinter}, which is a second
     * step away and leads back into an array that the map holds. A map whose value is the array
     * being printed would recurse until the stack ran out, and {@code toString()} on a map leaves
     * such a value at its identity string.
     */
    private static String printElement(Object element) {
        boolean oneStepAway =
                element == null
                        || (!element.getClass().isArray()
                                && !(element instanceof Map)
                                && declaresOwnToString(element.getClass()));
        return oneStepAway ? ValuePrinter.print(element) : String.valueOf(element);
    }

    private static String truncate(String text) {
        return text.length() > MAX_FIELD_VALUE_LENGTH
                ? text.substring(0, MAX_FIELD_VALUE_LENGTH) + "..."
                : text;
    }
}
