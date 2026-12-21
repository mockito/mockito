/*
 * Copyright (c) 2018 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockito.junit.jupiter;

import static org.junit.jupiter.api.extension.ExtensionContext.Namespace.create;
import static org.junit.platform.commons.support.AnnotationSupport.findAnnotatedFields;
import static org.junit.platform.commons.support.AnnotationSupport.findAnnotation;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.TestInstance.Lifecycle;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ExtensionContext.Namespace;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolutionException;
import org.junit.jupiter.api.extension.ParameterResolver;
import org.mockito.InjectMocks;
import org.mockito.Mockito;
import org.mockito.MockitoSession;
import org.mockito.ScopedMock;
import org.mockito.exceptions.base.MockitoException;
import org.mockito.internal.configuration.plugins.Plugins;
import org.mockito.internal.session.MockitoSessionLoggerAdapter;
import org.mockito.junit.MockitoJUnitRunner;
import org.mockito.junit.jupiter.resolver.CaptorParameterResolver;
import org.mockito.junit.jupiter.resolver.CompositeParameterResolver;
import org.mockito.junit.jupiter.resolver.MockParameterResolver;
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
 * With {@code TestInstance.Lifecycle.PER_CLASS}, Mockito creates fresh mocks before each test.
 * It also recreates objects it supplied for non-static {@link InjectMocks} fields so that their
 * constructors receive the current mocks. Objects supplied by the test are retained.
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
public class MockitoExtension implements BeforeEachCallback, AfterEachCallback, ParameterResolver {

    private static final Namespace MOCKITO = create("org.mockito");

    private static final String SESSION = "session", MOCKS = "mocks";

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

        List<InjectionTarget> targets = prepareInjectionTargets(context);
        MockitoSession session;
        try {
            targets.forEach(InjectionTarget::clear);
            session =
                    Mockito.mockitoSession()
                            .initMocks(testInstances.toArray())
                            .strictness(actualStrictness)
                            .logger(new MockitoSessionLoggerAdapter(Plugins.getMockitoLogger()))
                            .startMocking();
        } catch (RuntimeException | Error failure) {
            // A nested fixture can fail after the enclosing instance was already initialized.
            for (InjectionTarget target : targets) {
                try {
                    target.write(target.injected);
                } catch (RuntimeException | Error restorationFailure) {
                    if (restorationFailure != failure) {
                        failure.addSuppressed(restorationFailure);
                    }
                }
            }
            throw failure;
        }

        context.getStore(MOCKITO).put(MOCKS, new HashSet<>());
        context.getStore(MOCKITO).put(SESSION, session);
        targets.forEach(target -> target.injected = target.read());
    }

    // A nested test can have a different lifecycle from its enclosing test instance.
    private static List<InjectionTarget> prepareInjectionTargets(ExtensionContext context) {
        List<InjectionTarget> targets = new ArrayList<>();
        for (; context != null; context = context.getParent().orElse(null)) {
            if (!(context.getElement().orElse(null) instanceof Class<?>)
                    || context.getTestInstanceLifecycle().orElse(null) != Lifecycle.PER_CLASS) {
                continue;
            }

            Object instance = context.getRequiredTestInstance();
            ExtensionContext.Store store = context.getStore(MOCKITO);
            for (Field field : findAnnotatedFields(instance.getClass(), InjectMocks.class)) {
                if (Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                InjectionTarget target = store.get(field, InjectionTarget.class);
                if (target == null || target.instance != instance) {
                    target = new InjectionTarget(instance, field);
                }
                if (target.isManaged()) {
                    targets.add(target);
                    store.put(field, target);
                } else {
                    store.remove(field);
                }
            }
        }
        return targets;
    }

    private static class InjectionTarget {
        private final Object instance;
        private final Field field;
        private Object injected;

        InjectionTarget(Object instance, Field field) {
            this.instance = instance;
            this.field = field;
        }

        boolean isManaged() {
            Object current = read();
            if (current != null && current != injected) {
                return false; // The user supplied or replaced the target.
            }
            injected = current;
            return true;
        }

        void clear() {
            if (injected != null) {
                write(null);
            }
        }

        void write(Object value) {
            try {
                Plugins.getMemberAccessor().set(field, instance, value);
            } catch (IllegalAccessException e) {
                throw new MockitoException("Cannot set injection target " + field, e);
            }
        }

        Object read() {
            try {
                return Plugins.getMemberAccessor().get(field, instance);
            } catch (IllegalAccessException e) {
                throw new MockitoException("Cannot read injection target " + field, e);
            }
        }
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
        }
        return resolvedParameter;
    }
}
