/*
 * Copyright (c) 2026 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockitousage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.launcher.Launcher;
import org.junit.platform.launcher.LauncherDiscoveryRequest;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

class MockitoExtensionMemoryLeakTest {

    @Test
    void releases_interface_mock_with_self_reference_after_test() throws InterruptedException {
        InterfaceSelfReferenceCase.capturedRef = null;
        assertAllTestsPass(InterfaceSelfReferenceCase.class);
        assertGarbageCollected(InterfaceSelfReferenceCase.capturedRef, "interface self-ref mock");
    }

    @Test
    void releases_interface_mock_captured_in_lambda_cycle_after_test() throws InterruptedException {
        InterfaceLambdaCycleCase.capturedRef = null;
        assertAllTestsPass(InterfaceLambdaCycleCase.class);
        assertGarbageCollected(InterfaceLambdaCycleCase.capturedRef, "interface lambda-cycle mock");
    }

    @Test
    void releases_concrete_mock_with_self_reference_after_test() throws InterruptedException {
        ConcreteSelfReferenceCase.capturedRef = null;
        assertAllTestsPass(ConcreteSelfReferenceCase.class);
        assertGarbageCollected(ConcreteSelfReferenceCase.capturedRef, "concrete self-ref mock");
    }

    @Test
    void releases_concrete_mock_captured_in_lambda_cycle_after_test() throws InterruptedException {
        ConcreteLambdaCycleCase.capturedRef = null;
        assertAllTestsPass(ConcreteLambdaCycleCase.class);
        assertGarbageCollected(ConcreteLambdaCycleCase.capturedRef, "concrete lambda-cycle mock");
    }

    @Test
    void releases_method_parameter_concrete_mock_after_test() throws InterruptedException {
        MethodParameterConcreteMockCase.capturedRef = null;
        assertAllTestsPass(MethodParameterConcreteMockCase.class);
        assertGarbageCollected(
                MethodParameterConcreteMockCase.capturedRef, "method parameter concrete mock");
    }

    @Test
    void preserves_per_class_spies_constructor_mocks_before_all_and_static_mocks()
            throws InterruptedException {
        PerClassLifecycleCase.firstTestFieldMockRef = null;
        PerClassLifecycleCase.spyRef = null;
        PerClassLifecycleCase.constructorMockRef = null;

        assertAllTestsPass(PerClassLifecycleCase.class);

        assertGarbageCollected(
                PerClassLifecycleCase.firstTestFieldMockRef,
                "first test PER_CLASS @Mock field after overwrite");
        assertGarbageCollected(
                PerClassLifecycleCase.spyRef, "PER_CLASS @Spy field after class destroy");
        assertGarbageCollected(
                PerClassLifecycleCase.constructorMockRef,
                "PER_CLASS constructor @Mock after class destroy");

        // Static field mock must remain completely untouched and usable after test class finishes.
        when(PerClassLifecycleCase.STATIC_MOCK.ping()).thenReturn("still-alive");
        assertThat(PerClassLifecycleCase.STATIC_MOCK.ping()).isEqualTo("still-alive");
    }

    @Test
    void preserves_outer_per_class_mocks_and_spies_with_nested_per_method_tests() {
        assertAllTestsPass(OuterPerClassWithNestedPerMethodCase.class);
    }

    @Test
    void keeps_mocks_alive_until_outer_after_each_extensions_complete()
            throws InterruptedException {
        OuterAfterEachExtensionCase.outerAfterEachSawLiveMock = false;
        OuterAfterEachExtensionCase.capturedRef = null;

        assertAllTestsPass(OuterAfterEachExtensionCase.class);

        assertThat(OuterAfterEachExtensionCase.outerAfterEachSawLiveMock).isTrue();
        assertGarbageCollected(
                OuterAfterEachExtensionCase.capturedRef,
                "concrete mock after outer afterEach extension");
    }

    @Test
    void handles_scoped_static_mock_alongside_concrete_mocks() throws InterruptedException {
        ScopedAndConcreteMockCase.capturedRef = null;
        assertAllTestsPass(ScopedAndConcreteMockCase.class);
        assertThat(StaticHolder.value()).isEqualTo("real");
        assertGarbageCollected(
                ScopedAndConcreteMockCase.capturedRef, "concrete mock alongside MockedStatic");
    }

    @Test
    void releases_nested_per_method_mock_before_outer_per_class_teardown()
            throws InterruptedException {
        OuterPerClassSpyWithNestedPerMethodCase.outerSpyRef = null;
        OuterPerClassSpyWithNestedPerMethodCase.firstInnerMockRef = null;

        assertAllTestsPass(OuterPerClassSpyWithNestedPerMethodCase.class);

        assertGarbageCollected(
                OuterPerClassSpyWithNestedPerMethodCase.outerSpyRef,
                "outer PER_CLASS spy after outer teardown");
    }

    @Test
    void releases_per_method_constructor_mock_before_next_test() throws InterruptedException {
        PerMethodConstructorMockCase.firstConstructorMockRef = null;
        PerMethodConstructorMockCase.secondConstructorMockRef = null;

        assertAllTestsPass(PerMethodConstructorMockCase.class);

        assertGarbageCollected(
                PerMethodConstructorMockCase.secondConstructorMockRef,
                "second PER_METHOD constructor @Mock after test destroy");
    }

    @Test
    void preserves_per_class_inject_mocks_final_dependency_until_class_destroy()
            throws InterruptedException {
        PerClassInjectMocksFinalFieldCase.injectedMockRef = null;

        assertAllTestsPass(PerClassInjectMocksFinalFieldCase.class);

        assertGarbageCollected(
                PerClassInjectMocksFinalFieldCase.injectedMockRef,
                "PER_CLASS @InjectMocks final dependency mock after class destroy");
    }

    @Test
    void keeps_per_method_parameter_mock_alive_until_outer_after_each_completes()
            throws InterruptedException {
        OuterAfterEachWithMethodParamMockCase.outerAfterEachSawLiveParamMock = false;
        OuterAfterEachWithMethodParamMockCase.capturedRef = null;

        assertAllTestsPass(OuterAfterEachWithMethodParamMockCase.class);

        assertThat(OuterAfterEachWithMethodParamMockCase.outerAfterEachSawLiveParamMock).isTrue();
        assertGarbageCollected(
                OuterAfterEachWithMethodParamMockCase.capturedRef,
                "PER_METHOD parameter mock after outer afterEach extension");
    }

    @ExtendWith(MockitoExtension.class)
    static class InterfaceSelfReferenceCase {
        static WeakReference<SomeInterface> capturedRef;

        @Mock private SomeInterface itf;

        @Test
        void self_ref() {
            capturedRef = new WeakReference<>(itf);
            itf.accept(itf, new byte[1024]);
            verify(itf).accept(eq(itf), any());
        }
    }

    @ExtendWith(MockitoExtension.class)
    static class InterfaceLambdaCycleCase {
        static WeakReference<ExecutorService> capturedRef;

        @InjectMocks private InterfaceService myService;
        @Mock private Repository repository;
        @Mock private ExecutorService executorService;

        @Test
        void lambda_cycle() {
            capturedRef = new WeakReference<>(executorService);
            myService.process(new byte[1024]);
            verify(executorService).submit(any(Runnable.class));
        }
    }

    @ExtendWith(MockitoExtension.class)
    static class ConcreteSelfReferenceCase {
        static WeakReference<ConcreteAcceptor> capturedRef;

        @Mock private ConcreteAcceptor obj;

        @Test
        void self_ref() {
            capturedRef = new WeakReference<>(obj);
            obj.accept(obj, new byte[1024]);
            verify(obj).accept(eq(obj), any());
        }
    }

    @ExtendWith(MockitoExtension.class)
    static class ConcreteLambdaCycleCase {
        static WeakReference<ConcreteExecutor> capturedRef;

        @InjectMocks private ConcreteService myService;
        @Mock private ConcreteRepository repository;
        @Mock private ConcreteExecutor executorService;

        @Test
        void lambda_cycle() {
            capturedRef = new WeakReference<>(executorService);
            myService.process(new byte[1024]);
            verify(executorService).submit(any(Runnable.class));
        }
    }

    @ExtendWith(MockitoExtension.class)
    static class MethodParameterConcreteMockCase {
        static WeakReference<ConcreteAcceptor> capturedRef;

        @Test
        void param_mock(@Mock ConcreteAcceptor param) {
            capturedRef = new WeakReference<>(param);
            param.accept(param, new byte[1024]);
            verify(param).accept(eq(param), any());
        }
    }

    @ExtendWith(MockitoExtension.class)
    @TestInstance(TestInstance.Lifecycle.PER_CLASS)
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    static class PerClassLifecycleCase {
        static final ConcreteAcceptor STATIC_MOCK = mock(ConcreteAcceptor.class);
        static WeakReference<ConcreteAcceptor> firstTestFieldMockRef;
        static WeakReference<ConcreteAcceptor> spyRef;
        static WeakReference<ConcreteAcceptor> constructorMockRef;

        private final ConcreteAcceptor constructorMock;
        private ConcreteAcceptor beforeAllManualMock;

        @Mock private ConcreteAcceptor fieldMock;

        @Spy private ConcreteAcceptor fieldSpy = new ConcreteAcceptor();

        PerClassLifecycleCase(@Mock ConcreteAcceptor constructorMock) {
            this.constructorMock = constructorMock;
            constructorMockRef = new WeakReference<>(constructorMock);
        }

        @BeforeAll
        void setUpAll() {
            beforeAllManualMock = mock(ConcreteAcceptor.class);
        }

        @Test
        @Order(1)
        void first_test() {
            firstTestFieldMockRef = new WeakReference<>(fieldMock);
            spyRef = new WeakReference<>(fieldSpy);

            fieldMock.accept(fieldMock, new byte[1024]);
            fieldSpy.accept(fieldSpy, new byte[1024]);
            when(constructorMock.ping()).thenReturn("ctor-1");
            when(beforeAllManualMock.ping()).thenReturn("beforeAll-1");

            assertThat(constructorMock.ping()).isEqualTo("ctor-1");
            assertThat(beforeAllManualMock.ping()).isEqualTo("beforeAll-1");
            verify(fieldMock).accept(eq(fieldMock), any());
        }

        @Test
        @Order(2)
        void second_test() {
            // Spy, constructor mock, and @BeforeAll mock must still be usable across tests.
            fieldMock.accept(fieldMock, new byte[1024]);
            fieldSpy.accept(fieldSpy, new byte[1024]);
            when(constructorMock.ping()).thenReturn("ctor-2");
            when(beforeAllManualMock.ping()).thenReturn("beforeAll-2");

            assertThat(constructorMock.ping()).isEqualTo("ctor-2");
            assertThat(beforeAllManualMock.ping()).isEqualTo("beforeAll-2");
            verify(fieldMock).accept(eq(fieldMock), any());
            verify(fieldSpy).accept(eq(fieldSpy), any());
        }
    }

    @ExtendWith(MockitoExtension.class)
    @TestInstance(TestInstance.Lifecycle.PER_CLASS)
    static class OuterPerClassWithNestedPerMethodCase {
        @Mock private ConcreteAcceptor outerMock;
        @Spy private ConcreteAcceptor outerSpy = new ConcreteAcceptor();

        @Nested
        @TestInstance(TestInstance.Lifecycle.PER_METHOD)
        class InnerPerMethod {
            @Mock private ConcreteAcceptor innerMock;

            @Test
            void first_inner_test() {
                outerMock.accept(outerMock, new byte[1024]);
                outerSpy.accept(outerSpy, new byte[1024]);
                innerMock.accept(innerMock, new byte[1024]);
                verify(outerMock).accept(eq(outerMock), any());
                verify(outerSpy).accept(eq(outerSpy), any());
                verify(innerMock).accept(eq(innerMock), any());
            }

            @Test
            void second_inner_test() {
                outerMock.accept(outerMock, new byte[1024]);
                outerSpy.accept(outerSpy, new byte[1024]);
                innerMock.accept(innerMock, new byte[1024]);
                verify(outerMock).accept(eq(outerMock), any());
                verify(outerSpy).accept(eq(outerSpy), any());
                verify(innerMock).accept(eq(innerMock), any());
            }
        }
    }

    @ExtendWith(InspectMockInAfterEachExtension.class)
    @ExtendWith(MockitoExtension.class)
    static class OuterAfterEachExtensionCase {
        static boolean outerAfterEachSawLiveMock;
        static WeakReference<ConcreteAcceptor> capturedRef;

        @Mock ConcreteAcceptor fieldMock;

        @Test
        void test_with_outer_after_each() {
            capturedRef = new WeakReference<>(fieldMock);
            fieldMock.accept(fieldMock, new byte[1024]);
            verify(fieldMock).accept(eq(fieldMock), any());
        }
    }

    static class InspectMockInAfterEachExtension implements AfterEachCallback {
        @Override
        public void afterEach(ExtensionContext context) {
            OuterAfterEachExtensionCase testInstance =
                    (OuterAfterEachExtensionCase) context.getRequiredTestInstance();
            // Must not throw DisabledMockException because MockitoExtension clears in
            // preDestroyTestInstance (after all AfterEachCallbacks).
            testInstance.fieldMock.ping();
            OuterAfterEachExtensionCase.outerAfterEachSawLiveMock = true;
        }
    }

    @ExtendWith(MockitoExtension.class)
    static class ScopedAndConcreteMockCase {
        static WeakReference<ConcreteAcceptor> capturedRef;

        @Mock private MockedStatic<StaticHolder> staticMock;
        @Mock private ConcreteAcceptor concreteMock;

        @Test
        void uses_static_and_concrete_mock() {
            capturedRef = new WeakReference<>(concreteMock);
            staticMock.when(StaticHolder::value).thenReturn("mocked");
            assertThat(StaticHolder.value()).isEqualTo("mocked");
            concreteMock.accept(concreteMock, new byte[1024]);
            verify(concreteMock).accept(eq(concreteMock), any());
        }
    }

    @ExtendWith(MockitoExtension.class)
    @TestInstance(TestInstance.Lifecycle.PER_CLASS)
    static class OuterPerClassSpyWithNestedPerMethodCase {
        static WeakReference<ConcreteAcceptor> outerSpyRef;
        static WeakReference<ConcreteAcceptor> firstInnerMockRef;

        @Spy private ConcreteAcceptor outerSpy = new ConcreteAcceptor();

        @Nested
        @TestInstance(TestInstance.Lifecycle.PER_METHOD)
        @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
        class InnerPerMethod {
            @Mock private ConcreteAcceptor innerMock;

            @Test
            @Order(1)
            void first_inner_test() {
                outerSpyRef = new WeakReference<>(outerSpy);
                firstInnerMockRef = new WeakReference<>(innerMock);
                outerSpy.accept(outerSpy, new byte[1024]);
                innerMock.accept(innerMock, new byte[1024]);
                verify(outerSpy).accept(eq(outerSpy), any());
                verify(innerMock).accept(eq(innerMock), any());
            }

            @Test
            @Order(2)
            void second_inner_test() throws InterruptedException {
                // Inner PER_METHOD mock must be cleared on inner teardown while outer PER_CLASS
                // instance is still active.
                assertGarbageCollected(
                        firstInnerMockRef, "first inner PER_METHOD mock before outer teardown");
                outerSpy.accept(outerSpy, new byte[1024]);
                innerMock.accept(innerMock, new byte[1024]);
                verify(outerSpy).accept(eq(outerSpy), any());
                verify(innerMock).accept(eq(innerMock), any());
            }
        }
    }

    @ExtendWith(MockitoExtension.class)
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    static class PerMethodConstructorMockCase {
        static WeakReference<ConcreteAcceptor> firstConstructorMockRef;
        static WeakReference<ConcreteAcceptor> secondConstructorMockRef;

        private final ConcreteAcceptor constructorMock;

        PerMethodConstructorMockCase(@Mock ConcreteAcceptor constructorMock) {
            this.constructorMock = constructorMock;
        }

        @Test
        @Order(1)
        void first_test() {
            firstConstructorMockRef = new WeakReference<>(constructorMock);
            constructorMock.accept(constructorMock, new byte[1024]);
            verify(constructorMock).accept(eq(constructorMock), any());
        }

        @Test
        @Order(2)
        void second_test() throws InterruptedException {
            // PER_METHOD constructor mock must be cleared on method instance teardown, not
            // retained in the class store.
            assertGarbageCollected(
                    firstConstructorMockRef,
                    "first PER_METHOD constructor @Mock before class destroy");
            secondConstructorMockRef = new WeakReference<>(constructorMock);
            constructorMock.accept(constructorMock, new byte[1024]);
            verify(constructorMock).accept(eq(constructorMock), any());
        }
    }

    @ExtendWith(MockitoExtension.class)
    @TestInstance(TestInstance.Lifecycle.PER_CLASS)
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    static class PerClassInjectMocksFinalFieldCase {
        static WeakReference<ConcreteAcceptor> injectedMockRef;

        @Mock private ConcreteAcceptor dependency;

        @InjectMocks private FinalDependencyService service;

        @Test
        @Order(1)
        void first_test() {
            injectedMockRef = new WeakReference<>(service.dependency);
            when(service.dependency.ping()).thenReturn("first");
            assertThat(service.call()).isEqualTo("first");
            service.dependency.accept(service.dependency, new byte[1024]);
        }

        @Test
        @Order(2)
        void second_test() {
            // Retained @InjectMocks holds a final reference to the mock created in first_test;
            // it must remain usable across PER_CLASS tests until preDestroyTestInstance.
            when(service.dependency.ping()).thenReturn("second");
            assertThat(service.call()).isEqualTo("second");
            service.dependency.accept(service.dependency, new byte[1024]);
        }
    }

    @ExtendWith(InspectMethodParamMockInAfterEachExtension.class)
    @ExtendWith(MockitoExtension.class)
    static class OuterAfterEachWithMethodParamMockCase {
        static boolean outerAfterEachSawLiveParamMock;
        static WeakReference<ConcreteAcceptor> capturedRef;

        ConcreteAcceptor savedParamMock;

        @Test
        void test_with_method_param_mock_and_outer_after_each(@Mock ConcreteAcceptor paramMock) {
            savedParamMock = paramMock;
            capturedRef = new WeakReference<>(paramMock);
            paramMock.accept(paramMock, new byte[1024]);
            verify(paramMock).accept(eq(paramMock), any());
        }
    }

    static class InspectMethodParamMockInAfterEachExtension implements AfterEachCallback {
        @Override
        public void afterEach(ExtensionContext context) {
            OuterAfterEachWithMethodParamMockCase testInstance =
                    (OuterAfterEachWithMethodParamMockCase) context.getRequiredTestInstance();
            testInstance.savedParamMock.ping();
            OuterAfterEachWithMethodParamMockCase.outerAfterEachSawLiveParamMock = true;
        }
    }

    private static void assertAllTestsPass(Class<?> testClass) {
        LauncherDiscoveryRequest request =
                LauncherDiscoveryRequestBuilder.request().selectors(selectClass(testClass)).build();
        Launcher launcher = LauncherFactory.create();
        List<Throwable> failures = new ArrayList<>();
        int[] executedTests = {0};
        launcher.registerTestExecutionListeners(
                new TestExecutionListener() {
                    @Override
                    public void executionFinished(
                            TestIdentifier testIdentifier, TestExecutionResult result) {
                        if (testIdentifier.isTest()) {
                            executedTests[0]++;
                        }
                        if (result.getStatus() == TestExecutionResult.Status.FAILED) {
                            failures.add(
                                    result.getThrowable()
                                            .orElseGet(
                                                    () ->
                                                            new AssertionError(
                                                                    "Failed without throwable: "
                                                                            + testIdentifier)));
                        }
                    }
                });
        launcher.execute(request);
        assertThat(failures).isEmpty();
        assertThat(executedTests[0]).isGreaterThan(0);
    }

    private static void assertGarbageCollected(WeakReference<?> ref, String description)
            throws InterruptedException {
        assertThat(ref).as(description + " reference must be captured").isNotNull();
        for (int i = 0; i < 50 && ref.get() != null; i++) {
            System.gc();
            Thread.sleep(20);
        }
        assertThat(ref.get()).as(description + " should be garbage collected").isNull();
    }

    interface SomeInterface {
        void accept(SomeInterface itf, byte[] bytes);
    }

    interface Repository {
        void save(byte[] bytes);
    }

    static class InterfaceService {
        private ExecutorService exec;
        private Repository repos;

        void process(byte[] bytes) {
            exec.submit(() -> repos.save(bytes));
        }
    }

    static class ConcreteAcceptor {
        void accept(ConcreteAcceptor obj, byte[] bytes) {}

        String ping() {
            return "pong";
        }
    }

    static class ConcreteRepository {
        void save(byte[] bytes) {}
    }

    static class ConcreteExecutor {
        void submit(Runnable runnable) {}
    }

    static class ConcreteService {
        private ConcreteExecutor exec;
        private ConcreteRepository repos;

        void process(byte[] bytes) {
            exec.submit(() -> repos.save(bytes));
        }
    }

    static class StaticHolder {
        static String value() {
            return "real";
        }
    }

    static class FinalDependencyService {
        final ConcreteAcceptor dependency;

        FinalDependencyService(ConcreteAcceptor dependency) {
            this.dependency = dependency;
        }

        String call() {
            return dependency.ping();
        }
    }
}
