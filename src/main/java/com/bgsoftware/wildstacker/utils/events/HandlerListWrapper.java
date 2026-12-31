package com.bgsoftware.wildstacker.utils.events;

import com.bgsoftware.common.reflection.ReflectField;
import com.bgsoftware.wildstacker.WildStackerPlugin;
import org.bukkit.event.Event;
import org.bukkit.event.EventException;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.EventExecutor;
import org.bukkit.plugin.RegisteredListener;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class HandlerListWrapper extends HandlerList {

    private static final ReflectField<ArrayList<HandlerList>> ALL_HANDLERS = new ReflectField<>(
            HandlerList.class, ArrayList.class, "allLists");

    private static final ReflectField<EventExecutor> EVENT_EXECUTOR = new ReflectField<EventExecutor>(
            RegisteredListener.class, EventExecutor.class, "executor")
            .removeFinal();

    private static final WildStackerPlugin plugin = WildStackerPlugin.getPlugin();

    // Per thread: entities are damaged and pick items up on several region threads at once. With one field, a recall
    // on one thread switched every thread to ORIGINAL (other plugins' handlers ran twice, WildStacker's were skipped).
    private final ThreadLocal<Mode> mode = ThreadLocal.withInitial(() -> Mode.NEW);

    private final ThreadLocal<List<Event>> trackedEvents = new ThreadLocal<>();

    // Threads currently in ORIGINAL mode / tracking events. Almost always zero: every registered listener of these events
    // (damage, pickup) then answers from the counters and never reads a ThreadLocal, which was paid once per listener per
    // event on every region thread. A counter above zero only sends the threads to the ThreadLocal, so the modes stay
    // per thread; a missed decrement can only make the check slower, never wrong.
    private final AtomicInteger originalThreads = new AtomicInteger();
    private final AtomicInteger trackingThreads = new AtomicInteger();

    private volatile SplitListeners splitListeners;

    public HandlerListWrapper(HandlerList original) {
        this.injectHandlerList(original);

        RegisteredListener trackEventListener = new RegisteredListener(
                new Listener() {
                },
                new TrackEventExecutor(),
                EventPriority.LOWEST,
                plugin,
                true);
        super.register(trackEventListener);

        // Copy listeners of WildStacker to this HandlerList
        for (RegisteredListener registeredListener : original.getRegisteredListeners()) {
            register(registeredListener);
        }
    }

    public void setMode(Mode mode) {
        Mode previous = this.mode.get();
        if (previous == mode)
            return;

        this.mode.set(mode);

        if (mode == Mode.ORIGINAL)
            this.originalThreads.incrementAndGet();
        else
            this.originalThreads.decrementAndGet();
    }

    public void setOriginal() {
        setMode(Mode.ORIGINAL);
    }

    public void setNew() {
        setMode(Mode.NEW);
    }

    public void startTrackEvents() {
        boolean alreadyTracking = this.trackedEvents.get() != null;
        this.trackedEvents.set(new LinkedList<>());
        if (!alreadyTracking)
            this.trackingThreads.incrementAndGet();
    }

    public List<Event> endTrackEvents() {
        List<Event> trackedEvents = this.trackedEvents.get();
        this.trackedEvents.remove();
        if (trackedEvents != null)
            this.trackingThreads.decrementAndGet();
        return trackedEvents;
    }

    /**
     * Each damage event is called twice, and went through every listener both times for nothing: the first call only runs
     * ours, the second only the others. Each call now gets its own listeners, with their own executor: there is no mode
     * left to check for each of them.
     */
    @Override
    public RegisteredListener[] getRegisteredListeners() {
        RegisteredListener[] baked = super.getRegisteredListeners();

        // The tracker answers in both modes, in the order of the full list
        if (this.trackingThreads.get() != 0 && this.trackedEvents.get() != null)
            return baked;

        SplitListeners splitListeners = this.splitListeners;
        if (splitListeners == null || splitListeners.baked != baked)
            this.splitListeners = splitListeners = new SplitListeners(baked);

        return this.originalThreads.get() != 0 && this.mode.get() == Mode.ORIGINAL ?
                splitListeners.originalListeners : splitListeners.newListeners;
    }

    @Override
    public synchronized void register(RegisteredListener listener) {
        EventExecutor eventExecutor = EVENT_EXECUTOR.get(listener);
        if (!(eventExecutor instanceof WrappedEventExecutor)) {
            Mode callMode = listener.getPlugin() == plugin ? Mode.NEW : Mode.ORIGINAL;
            WrappedEventExecutor wrappedEventExecutor = new WrappedEventExecutor(eventExecutor, callMode);
            EVENT_EXECUTOR.set(listener, wrappedEventExecutor);
        }
        super.register(listener);
    }

    @Override
    public void registerAll(Collection<RegisteredListener> listeners) {
        for (RegisteredListener listener : listeners) {
            register(listener);
        }
    }

    private void injectHandlerList(HandlerList original) {
        ArrayList<HandlerList> allHandlers = ALL_HANDLERS.get(null);
        allHandlers.remove(original);
        allHandlers.add(this);
    }

    private static final class SplitListeners {

        // A list which changes is baked into another array
        private final RegisteredListener[] baked;
        private final RegisteredListener[] newListeners;
        private final RegisteredListener[] originalListeners;

        SplitListeners(RegisteredListener[] baked) {
            this.baked = baked;
            this.newListeners = select(baked, Mode.NEW);
            this.originalListeners = select(baked, Mode.ORIGINAL);
        }

        private static RegisteredListener[] select(RegisteredListener[] baked, Mode mode) {
            List<RegisteredListener> selected = new ArrayList<>(baked.length);
            for (RegisteredListener listener : baked) {
                EventExecutor executor = EVENT_EXECUTOR.get(listener);
                if (executor instanceof TrackEventExecutor)
                    continue;
                if (!(executor instanceof WrappedEventExecutor))
                    selected.add(listener);
                else if (((WrappedEventExecutor) executor).callMode == mode)
                    selected.add(new RegisteredListener(listener.getListener(), ((WrappedEventExecutor) executor).original,
                            listener.getPriority(), listener.getPlugin(), listener.isIgnoringCancelled()));
            }
            return selected.toArray(new RegisteredListener[0]);
        }

    }

    private class WrappedEventExecutor implements EventExecutor {

        private final EventExecutor original;
        private final Mode callMode;

        WrappedEventExecutor(EventExecutor original, Mode callMode) {
            this.original = original;
            this.callMode = callMode;
        }

        @Override
        public void execute(Listener listener, Event event) throws EventException {
            Mode current = HandlerListWrapper.this.originalThreads.get() == 0 ?
                    Mode.NEW : HandlerListWrapper.this.mode.get();
            if (this.callMode == current) {
                this.original.execute(listener, event);
            }
        }

    }

    private class TrackEventExecutor implements EventExecutor {

        @Override
        public void execute(Listener listener, Event event) {
            if (trackingThreads.get() == 0)
                return;

            List<Event> tracked = trackedEvents.get();
            if (tracked != null)
                tracked.add(event);
        }

    }

    public enum Mode {

        ORIGINAL,
        NEW

    }

}
