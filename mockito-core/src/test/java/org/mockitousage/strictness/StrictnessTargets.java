/*
 * Copyright (c) 2026 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockitousage.strictness;

/**
 * Test utility classes that simulate invocation of static, construction and singleton mocks in
 * production code, i.e. in a different source file than the test that stubs them.
 */
class StrictnessTargets {

    static String invokeStaticSimpleMethod(String argument) {
        return StaticTarget.simpleMethod(argument);
    }

    static String invokeSingletonSimpleMethod(String argument) {
        return SingletonTarget.INSTANCE.simpleMethod(argument);
    }

    static String invokeConstructionSimpleMethod(ConstructionTarget target, String argument) {
        return target.simpleMethod(argument);
    }

    static class StaticTarget {

        static String simpleMethod(String argument) {
            return argument;
        }
    }

    static class ConstructionTarget {

        String simpleMethod(String argument) {
            return argument;
        }
    }

    static class SingletonTarget {

        static final SingletonTarget INSTANCE = new SingletonTarget();

        String simpleMethod(String argument) {
            return argument;
        }
    }
}
