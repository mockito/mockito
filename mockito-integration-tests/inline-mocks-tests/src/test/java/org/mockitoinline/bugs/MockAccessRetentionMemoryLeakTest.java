/*
 * Copyright (c) 2026 Mockito contributors
 * This program is made available under the terms of the MIT License.
 */
package org.mockitoinline.bugs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.withSettings;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.lang.ref.WeakReference;
import java.util.concurrent.ExecutorService;

import org.junit.Test;

public class MockAccessRetentionMemoryLeakTest {

    @Test
    public void no_memory_leak_when_interface_mock_receives_itself_as_argument()
            throws InterruptedException {
        WeakReference<SomeInterface> ref = createSelfReferencingInterfaceMock();

        assertGarbageCollected(ref, "interface mock with self-reference");
    }

    @Test
    public void no_memory_leak_when_interface_mock_receives_lambda_capturing_mock()
            throws InterruptedException {
        WeakReference<ExecutorService> ref = createLambdaCycleInterfaceMock();

        assertGarbageCollected(ref, "interface mock captured via lambda");
    }

    @Test
    public void no_memory_leak_when_abstract_class_mock_receives_itself_as_argument()
            throws InterruptedException {
        WeakReference<AbstractAcceptor> ref = createSelfReferencingAbstractClassMock();

        assertGarbageCollected(ref, "abstract class mock with self-reference");
    }

    @Test
    public void no_memory_leak_when_serializable_mock_is_deserialized_and_self_referenced()
            throws IOException, ClassNotFoundException, InterruptedException {
        WeakReference<SerializableAcceptor> ref = createDeserializedSelfReferencingMock();

        assertGarbageCollected(ref, "deserialized serializable mock with self-reference");
    }

    private static WeakReference<SomeInterface> createSelfReferencingInterfaceMock() {
        SomeInterface itf = mock(SomeInterface.class);
        itf.accept(itf, new byte[1024]);
        verify(itf).accept(eq(itf), any());
        return new WeakReference<>(itf);
    }

    private static WeakReference<ExecutorService> createLambdaCycleInterfaceMock() {
        ExecutorService exec = mock(ExecutorService.class);
        Repository repos = mock(Repository.class);
        MyService service = new MyService(exec, repos);
        service.process(new byte[1024]);
        verify(exec).submit(any(Runnable.class));
        return new WeakReference<>(exec);
    }

    private static WeakReference<AbstractAcceptor> createSelfReferencingAbstractClassMock() {
        AbstractAcceptor acceptor = mock(AbstractAcceptor.class);
        acceptor.accept(acceptor, new byte[1024]);
        acceptor.concreteAccept(acceptor);
        verify(acceptor).accept(eq(acceptor), any());
        verify(acceptor).concreteAccept(eq(acceptor));
        return new WeakReference<>(acceptor);
    }

    private static WeakReference<SerializableAcceptor> createDeserializedSelfReferencingMock()
            throws IOException, ClassNotFoundException {
        SerializableAcceptor original =
                mock(SerializableAcceptor.class, withSettings().serializable());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ObjectOutputStream oos = new ObjectOutputStream(out)) {
            oos.writeObject(original);
        }
        SerializableAcceptor deserialized;
        try (ObjectInputStream ois =
                new ObjectInputStream(new ByteArrayInputStream(out.toByteArray()))) {
            deserialized = (SerializableAcceptor) ois.readObject();
        }
        deserialized.accept(deserialized);
        verify(deserialized).accept(eq(deserialized));
        return new WeakReference<>(deserialized);
    }

    private static void assertGarbageCollected(WeakReference<?> ref, String description)
            throws InterruptedException {
        for (int i = 0; i < 50 && ref.get() != null; i++) {
            System.gc();
            Thread.sleep(20);
        }
        assertThat(ref.get()).as(description + " should be garbage collected").isNull();
    }

    private interface SomeInterface {
        void accept(SomeInterface itf, byte[] bytes);
    }

    private interface Repository {
        void save(byte[] bytes);
    }

    private static final class MyService {
        private final ExecutorService exec;
        private final Repository repos;

        private MyService(ExecutorService exec, Repository repos) {
            this.exec = exec;
            this.repos = repos;
        }

        void process(byte[] bytes) {
            exec.submit(() -> repos.save(bytes));
        }
    }

    private abstract static class AbstractAcceptor {
        abstract void accept(AbstractAcceptor other, byte[] bytes);

        void concreteAccept(AbstractAcceptor other) {}
    }

    private interface SerializableAcceptor extends Serializable {
        void accept(SerializableAcceptor other);
    }
}
