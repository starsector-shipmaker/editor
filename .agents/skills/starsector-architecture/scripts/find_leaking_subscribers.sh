#!/bin/bash
# Scans src/main/java for EventBus.subscribe() calls that pass a lambda without a lifecycle parent.
# Passing an anonymous lambda directly to WeakHashMap-backed subscribers causes it to be immediately GC'd.
# Also prefer EventBus.subscribe(parent, EventClass.class, ClassName::handler) on painters/overseers so closures do not retain `this`.
echo "Scanning src/main/java for dangerous anonymous EventBus.subscribe(event -> ...) calls..."
grep -rnE "EventBus\\.subscribe\\([[:space:]]*[A-Za-z0-9_]+[[:space:]]*-\>" src/main/java
if [ $? -ne 0 ]; then
  echo "No dangerous anonymous EventBus subscriptions found."
fi
