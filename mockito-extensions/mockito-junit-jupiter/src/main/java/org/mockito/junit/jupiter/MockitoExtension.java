/*
 * Copyright (c) 2018 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockito.junit.jupiter;

import static org.junit.jupiter.api.extension.ExtensionContext.Namespace.create;
import static org.junit.platform.commons.support.AnnotationSupport.findAnnotation;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ExtensionContext.Namespace;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolutionException;
import org.junit.jupiter.api.extension.ParameterResolver;
import org.junit.jupiter.api.extension.TestInstancePreDestroyCallback;
import org.mockito.Mockito;
import org.mockito.MockitoSession;
import org.mockito.ScopedMock;
import org.mockito.Spy;
import org.mockito.internal.configuration.plugins.Plugins;
import org.mockito.internal.session.MockitoSessionLoggerAdapter;
import org.mockito.internal.util.MockUtil;
import org.mockito.junit.MockitoJUnitRunner;
import org.mockito.junit.jupiter.resolver.CaptorParameterResolver;
import org.mockito.junit.jupiter.resolver.CompositeParameterResolver;
import org.mockito.junit.jupiter.resolver.MockParameterResolver;
import org.mockito.listeners.MockCreationListener;
import org.mockito.mock.MockCreationSettings;
import org.mockito.plugins.MemberAccessor;
import org.mockito.quality.Strictness;

/**
 * Extension that initializes mocks and handles strict stubbings. This extension is the JUnit Jupiter equivalent
 * of our JUnit4 {@link MockitoJUnitRunner}.
 *
 * Example usage:
 *
 * <pre class="code"><code class="java">
 * <b>&#064;ExtendWith(MockitoExtension.class)</b>
 * public class ExampleTest {
 *
 *     &#064;Mock
 *     private List&lt;Integer&gt; list;
 *
 *     &#064;Test
 *     public void shouldDoSomething() {
 *         list.add(100);
 *     }
 * }
 * </code></pre>
 *
 * If you would like to configure the used strictness for the test class, use {@link MockitoSettings}.
 *
 * <pre class="code"><code class="java">
 * <b>&#064;MockitoSettings(strictness = Strictness.STRICT_STUBS)</b>
 * public class ExampleTest {
 *
 *     &#064;Mock
 *     private List&lt;Integer&gt; list;
 *
 *     &#064;Test
 *     public void shouldDoSomething() {
 *         list.add(100);
 *     }
 * }
 * </code></pre>
 *
 * This extension also supports JUnit Jupiter's method parameters.
 * Use parameters for initialization of mocks that you use only in that specific test method.
 * In other words, where you would initialize local mocks in JUnit 4 by calling {@link Mockito#mock(Class)},
 * use the method parameter. This is especially beneficial when initializing a mock with generics, as you no
 * longer get a warning about "Unchecked assignment".
 * Please refer to JUnit Jupiter's documentation to learn when method parameters are useful.
 *
 * <pre class="code"><code class="java">
 * <b>&#064;ExtendWith(MockitoExtension.class)</b>
 * public class ExampleTest {
 *
 *     &#064;Mock
 *     private List&lt;Integer&gt; sharedList;
 *
 *     &#064;Test
 *     public void shouldDoSomething() {
 *         sharedList.add(100);
 *     }
 *
 *     &#064;Test
 *     public void hasLocalMockInThisTest(@Mock List&lt;Integer&gt; localList) {
 *         localList.add(100);
 *         sharedList.add(100);
 *     }
 * }
 * </code></pre>
 *
 * Lastly, the extension supports JUnit Jupiter's constructor parameters.
 * This allows you to do setup work in the constructor and set
 * your fields to <code>final</code>.
 * Please refer to JUnit Jupiter's documentation to learn when constructor parameters are useful.
 *
 * <pre class="code"><code class="java">
 * <b>&#064;ExtendWith(MockitoExtension.class)</b>
 * public class ExampleTest {
 *
 *      private final List&lt;Integer&gt; sharedList;
 *
 *      ExampleTest(&#064;Mock sharedList) {
 *          this.sharedList = sharedList;
 *      }
 *
 *      &#064;Test
 *      public void shouldDoSomething() {
 *          sharedList.add(100);
 *      }
 * }
 * </code></pre>
 */
public class MockitoExtension
        implements BeforeEachCallback,
                AfterEachCallback,
                TestInstancePreDestroyCallback,
                ParameterResolver {

    private static final Namespace MOCKITO = create("org.mockito");

    private static final String SESSION = "session",
            MOCKS = "mocks",
            INSTANCE_MOCKS = "instanceMocks",
            REINIT_MOCKS = "reinitMocks",
            PARAMETER_MOCKS = "parameterMocks";

    private final Strictness strictness;

    private final ParameterResolver parameterResolver;

    // This constructor is invoked by JUnit Jupiter via reflection or ServiceLoader
    @SuppressWarnings("unused")
    public MockitoExtension() {
        this(Strictness.STRICT_STUBS);
    }

    private MockitoExtension(Strictness strictness) {
        this.strictness = strictness;
        this.parameterResolver =
                new CompositeParameterResolver(
                        new MockParameterResolver(), new CaptorParameterResolver());
    }

    /**
     * Callback that is invoked <em>before</em> each test is invoked.
     *
     * @param context the current extension context; never {@code null}
     */
    @Override
    public void beforeEach(final ExtensionContext context) {
        List<Object> testInstances = context.getRequiredTestInstances().getAllInstances();

        Strictness actualStrictness =
                this.retrieveAnnotationFromTestClasses(context)
                        .map(MockitoSettings::strictness)
                        .orElse(strictness);

        List<Object> createdMocks = new ArrayList<>();
        MockCreationListener creationListener = new InlineMockCreationListener(createdMocks);
        MockitoSession session;
        Mockito.framework().addListener(creationListener);
        try {
            session =
                    Mockito.mockitoSession()
                            .initMocks(testInstances.toArray())
                            .strictness(actualStrictness)
                            .logger(new MockitoSessionLoggerAdapter(Plugins.getMockitoLogger()))
                            .startMocking();
        } finally {
            Mockito.framework().removeListener(creationListener);
            trackCreatedMocks(context, testInstances, createdMocks);
        }

        context.getStore(MOCKITO).put(MOCKS, new HashSet<>());
        context.getStore(MOCKITO).put(SESSION, session);
    }

    private Optional<MockitoSettings> retrieveAnnotationFromTestClasses(
            final ExtensionContext context) {
        ExtensionContext currentContext = context;
        Optional<MockitoSettings> annotation;

        do {
            annotation = findAnnotation(currentContext.getElement(), MockitoSettings.class);

            if (currentContext.getParent().isEmpty()) {
                break;
            }

            currentContext = currentContext.getParent().get();
        } while (annotation.isEmpty() && currentContext != context.getRoot());

        return annotation;
    }

    /**
     * Callback that is invoked <em>after</em> each test has been invoked.
     *
     * @param context the current extension context; never {@code null}
     */
    @Override
    @SuppressWarnings("unchecked")
    public void afterEach(ExtensionContext context) {
        ExtensionContext.Store store = context.getStore(MOCKITO);

        Optional.ofNullable(store.remove(MOCKS, Set.class))
                .ifPresent(mocks -> mocks.forEach(mock -> ((ScopedMock) mock).closeOnDemand()));

        Optional.ofNullable(store.remove(SESSION, MockitoSession.class))
                .ifPresent(
                        session ->
                                session.finishMocking(
                                        context.getExecutionException().orElse(null)));

        Optional.ofNullable(store.remove(PARAMETER_MOCKS, List.class))
                .ifPresent(MockitoExtension::clearInlineMocks);
    }

    /**
     * Callback that is invoked right before a test instance is destroyed, clearing inline mocks
     * owned by that instance so reference cycles through recorded invocations cannot retain it.
     *
     * @param context the current extension context; never {@code null}
     */
    @Override
    @SuppressWarnings("unchecked")
    public void preDestroyTestInstance(ExtensionContext context) {
        ExtensionContext.Store store = context.getStore(MOCKITO);

        Optional.ofNullable(store.remove(INSTANCE_MOCKS, List.class))
                .ifPresent(MockitoExtension::clearInlineMocks);

        Optional.ofNullable(store.remove(REINIT_MOCKS, List.class))
                .ifPresent(MockitoExtension::clearInlineMocks);

        Optional.ofNullable(store.remove(PARAMETER_MOCKS, List.class))
                .ifPresent(MockitoExtension::clearInlineMocks);
    }

    @Override
    public boolean supportsParameter(ParameterContext parameterContext, ExtensionContext context)
            throws ParameterResolutionException {
        return parameterResolver.supportsParameter(parameterContext, context);
    }

    @Override
    @SuppressWarnings("unchecked")
    public Object resolveParameter(ParameterContext parameterContext, ExtensionContext context)
            throws ParameterResolutionException {
        Object resolvedParameter = parameterResolver.resolveParameter(parameterContext, context);
        if (resolvedParameter instanceof ScopedMock) {
            context.getStore(MOCKITO).get(MOCKS, Set.class).add(resolvedParameter);
        } else if (MockUtil.isMock(resolvedParameter)) {
            String key =
                    parameterContext.getDeclaringExecutable() instanceof Constructor
                            ? INSTANCE_MOCKS
                            : PARAMETER_MOCKS;
            getOrCreateMockList(context, key).add(resolvedParameter);
        }
        return resolvedParameter;
    }

    @SuppressWarnings("unchecked")
    private static void trackCreatedMocks(
            ExtensionContext context, List<Object> testInstances, List<Object> createdMocks) {
        List<Object> perClassInstances = null;
        List<ExtensionContext> perClassOwners = null;
        for (Object testInstance : testInstances) {
            ExtensionContext owner = findOwningContext(context, testInstance);
            if (owner != context) {
                if (perClassInstances == null) {
                    perClassInstances = new ArrayList<>();
                    perClassOwners = new ArrayList<>();
                }
                perClassInstances.add(testInstance);
                perClassOwners.add(owner);
            }
        }

        if (perClassInstances == null) {
            if (!createdMocks.isEmpty()) {
                getOrCreateMockList(context, INSTANCE_MOCKS).addAll(createdMocks);
            }
            return;
        }

        // For PER_CLASS test instances, @Mock fields were just overwritten with fresh mocks while
        // @Spy fields were reset in place. Clear previously created mocks that are no longer held
        // by any @Spy field on their owning PER_CLASS instance.
        for (int i = 0; i < perClassInstances.size(); i++) {
            Object instance = perClassInstances.get(i);
            ExtensionContext owner = perClassOwners.get(i);
            List<Object> previousMocks = owner.getStore(MOCKITO).remove(REINIT_MOCKS, List.class);
            if (previousMocks != null && !previousMocks.isEmpty()) {
                Set<Object> liveSpies = collectFieldValues(instance, true);
                for (Object previousMock : previousMocks) {
                    if (liveSpies.contains(previousMock)) {
                        getOrCreateMockList(owner, INSTANCE_MOCKS).add(previousMock);
                    } else {
                        Mockito.framework().clearInlineMock(previousMock);
                    }
                }
            }
        }

        if (createdMocks.isEmpty()) {
            return;
        }

        // Attribute each newly created mock to its owning PER_CLASS context (if stored on a
        // PER_CLASS instance) or to the current method context otherwise.
        List<Set<Object>> perClassAllFieldValues = new ArrayList<>(perClassInstances.size());
        List<Set<Object>> perClassSpyFieldValues = new ArrayList<>(perClassInstances.size());
        for (Object instance : perClassInstances) {
            perClassAllFieldValues.add(collectFieldValues(instance, false));
            perClassSpyFieldValues.add(collectFieldValues(instance, true));
        }

        ExtensionContext innermostOwner =
                findOwningContext(context, testInstances.get(testInstances.size() - 1));
        for (Object mock : createdMocks) {
            boolean assigned = false;
            for (int i = 0; i < perClassInstances.size(); i++) {
                if (perClassSpyFieldValues.get(i).contains(mock)) {
                    getOrCreateMockList(perClassOwners.get(i), INSTANCE_MOCKS).add(mock);
                    assigned = true;
                    break;
                }
                if (perClassAllFieldValues.get(i).contains(mock)) {
                    getOrCreateMockList(perClassOwners.get(i), REINIT_MOCKS).add(mock);
                    assigned = true;
                    break;
                }
            }
            if (!assigned) {
                if (innermostOwner == context) {
                    getOrCreateMockList(context, INSTANCE_MOCKS).add(mock);
                } else {
                    getOrCreateMockList(innermostOwner, REINIT_MOCKS).add(mock);
                }
            }
        }
    }

    private static ExtensionContext findOwningContext(
            ExtensionContext context, Object testInstance) {
        ExtensionContext owner = context;
        ExtensionContext current = context;
        while (current != null) {
            if (current.getTestInstance().orElse(null) == testInstance) {
                owner = current;
            }
            current = current.getParent().orElse(null);
        }
        return owner;
    }

    private static Set<Object> collectFieldValues(Object testInstance, boolean spyOnly) {
        Set<Object> values = Collections.newSetFromMap(new IdentityHashMap<>());
        MemberAccessor accessor = Plugins.getMemberAccessor();
        Class<?> clazz = testInstance.getClass();
        while (clazz != Object.class) {
            for (Field field : clazz.getDeclaredFields()) {
                if (spyOnly && !field.isAnnotationPresent(Spy.class)) {
                    continue;
                }
                try {
                    Object value = accessor.get(field, testInstance);
                    if (value != null) {
                        values.add(value);
                    }
                } catch (Exception ignored) {
                    // Best-effort field inspection for PER_CLASS ownership attribution.
                }
            }
            clazz = clazz.getSuperclass();
        }
        return values;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> getOrCreateMockList(ExtensionContext context, String key) {
        return context.getStore(MOCKITO)
                .getOrComputeIfAbsent(key, k -> new ArrayList<>(), List.class);
    }

    private static void clearInlineMocks(List<Object> mocks) {
        for (Object mock : mocks) {
            Mockito.framework().clearInlineMock(mock);
        }
    }

    private static final class InlineMockCreationListener implements MockCreationListener {

        private final List<Object> createdMocks;

        private InlineMockCreationListener(List<Object> createdMocks) {
            this.createdMocks = createdMocks;
        }

        @Override
        public void onMockCreated(Object mock, MockCreationSettings<?> settings) {
            createdMocks.add(mock);
        }
    }
}
