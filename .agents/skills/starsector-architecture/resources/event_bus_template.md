# EventBus Event Creation & Subscription Template

### 1. Define the Event
Create a simple record class under `shipeditor.communication.events`:

```java
package shipeditor.communication.events.viewer.layers;

import shipeditor.communication.events.BusEvent;
import shipeditor.components.viewer.layers.ViewerLayer;

public record CustomLayerEvent(ViewerLayer layer, String action) implements BusEvent {
}
```

### 2. Subscribe (Stateless Weak Parent Preferred)
Bind the subscriber to a parent Swing/AWT component or painter lifecycle so subscriptions are reclaimed cleanly when the parent is garbage-collected. Prefer the stateless `BiConsumer<P, T>` overload (`ParentType::handler`) for painters and overseers so closures do not retain strong `this` references back to the parent:

```java
// Preferred stateless overload (no strong `this` capture in listener):
EventBus.subscribe(this, CustomLayerEvent.class, MyPainter::handleCustomEvent);

// Also supported when handler does not create a retention cycle back to lifecycleParent:
EventBus.subscribe(this, CustomLayerEvent.class, checked -> {
    handleCustomEvent(checked.layer(), checked.action());
});

// General listener for multiple event types:
EventBus.subscribe(this, event -> {
    if (event instanceof CustomLayerEvent checked) {
        handleCustomEvent(checked.layer(), checked.action());
    }
});
```

Note: `EventBus.publish(event)` automatically marshals background-thread calls onto the Swing EDT via `SwingUtilities.invokeLater()`.

### 3. Clean Up Subscriptions
When a layer or component is explicitly removed or disposed:

```java
EventBus.unsubscribeByParent(this);
```
