package cn.craftismine.paper;

import java.util.*;

/** Retain no strong references to completed events. */
final class Once<T> {
    private final Set<T> events = Collections.newSetFromMap(new WeakHashMap<>());
    boolean first(T event) { return events.add(event); }
    void clear() { events.clear(); }
}
