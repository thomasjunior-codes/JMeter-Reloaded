/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to you under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.apache.jmeter.gui.modern;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import org.apiguardian.api.API;

/**
 * Pauses a test run started from the GUI: while paused, every thread waits before its next sample, through the
 * {@link RunPauseTimer} that the GUI adds to the tree it runs. Samples already in flight complete. Timers of the
 * plan such as the scheduler duration keep counting.
 */
@API(since = "6.0", status = API.Status.EXPERIMENTAL)
public final class RunPause {
    private static final Object LOCK = new Object();
    private static final List<Consumer<Boolean>> LISTENERS = new CopyOnWriteArrayList<>();
    private static volatile boolean paused;

    private RunPause() {
    }

    /** @return whether the running test is paused */
    public static boolean isPaused() {
        return paused;
    }

    /**
     * Pauses or resumes the running test.
     *
     * @param pause {@code true} to pause, {@code false} to resume
     */
    public static void setPaused(boolean pause) {
        synchronized (LOCK) {
            if (paused == pause) {
                return;
            }
            paused = pause;
            LOCK.notifyAll();
        }
        for (Consumer<Boolean> listener : LISTENERS) {
            listener.accept(pause);
        }
    }

    /** Called with {@code true} when a test is paused and {@code false} when it resumes. */
    static void addListener(Consumer<Boolean> listener) {
        LISTENERS.add(listener);
    }

    /** Blocks the calling sampler thread while the test is paused; returns at once when it is interrupted. */
    static void awaitResume() {
        if (!paused) {
            return;
        }
        synchronized (LOCK) {
            try {
                while (paused) {
                    LOCK.wait(250);
                }
            } catch (InterruptedException e) {
                // stopping the test interrupts the threads
                Thread.currentThread().interrupt();
            }
        }
    }
}
