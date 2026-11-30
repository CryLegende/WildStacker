package com.bgsoftware.wildstacker.utils.entity;

import java.util.Optional;

public final class FutureEntityTracker<T> {

    // SkyHand: tracking starts and ends inside one event chain (a split, a shear, an egg), on the thread of that chain;
    // on Opale several region threads run such chains at once, so each thread keeps its own state.
    private final ThreadLocal<State<T>> state = ThreadLocal.withInitial(State::new);

    private static final class State<T> {
        private T trackedData;
        private int entitiesToTrack;
    }

    public FutureEntityTracker() {
    }

    public void startTracking(T trackedData, int entitiesToTrack) {
        State<T> state = this.state.get();
        state.trackedData = trackedData;
        state.entitiesToTrack = entitiesToTrack;
    }

    public void resetTracker() {
        State<T> state = this.state.get();
        if (state.entitiesToTrack > 0) {
            state.entitiesToTrack = 0;
        }
    }

    public Optional<T> getTrackedData() {
        return Optional.ofNullable(this.state.get().trackedData);
    }

    public void decreaseTrackCount() {
        State<T> state = this.state.get();
        if (--state.entitiesToTrack == 0)
            state.trackedData = null;
    }

}
