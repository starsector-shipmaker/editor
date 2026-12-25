package shipeditor.communication;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import shipeditor.communication.events.BusEvent;

import javax.swing.SwingUtilities;
import java.lang.ref.WeakReference;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class EventBusWeakLifecycleTest {

    private record TestPingEvent(int value) implements BusEvent {
    }

    @BeforeEach
    @AfterEach
    void clearEventBus() throws Exception {
        SwingUtilities.invokeAndWait(EventBus::reset);
    }

    @Test
    void statelessBiConsumerSubscriptionAllowsParentGarbageCollection() throws Exception {
        AtomicInteger deliveries = new AtomicInteger();
        AtomicReference<WeakReference<Object>> parentRefBox = new AtomicReference<>();

        SwingUtilities.invokeAndWait(() -> {
            Object parent = new Object();
            parentRefBox.set(new WeakReference<>(parent));
            EventBus.subscribe(parent, TestPingEvent.class, (target, event) -> deliveries.addAndGet(event.value()));
            EventBus.publish(new TestPingEvent(3));
        });
        assertEquals(3, deliveries.get());

        // Pump an empty EDT event so the previous InvocationEvent is no longer live on EDT.
        SwingUtilities.invokeAndWait(() -> { });

        WeakReference<Object> parentRef = parentRefBox.get();
        for (int i = 0; i < 20 && parentRef.get() != null; i++) {
            System.gc();
            Thread.sleep(20);
        }
        assertNull(parentRef.get(), "Parent should not be strongly retained by EventBus subscription");

        SwingUtilities.invokeAndWait(() -> EventBus.publish(new TestPingEvent(7)));
        assertEquals(3, deliveries.get());
    }
}
