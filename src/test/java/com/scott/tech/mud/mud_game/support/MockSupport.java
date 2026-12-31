package com.scott.tech.mud.mud_game.support;

import org.mockito.stubbing.Stubber;
import org.springframework.lang.NonNull;
import org.springframework.scheduling.TaskScheduler;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;

public final class MockSupport {
    private MockSupport() {}

    /**
     * Only for recording or verifying calls on Mockito mocks. Mockito registers
     * the matcher separately and may return a null placeholder, even when the
     * Spring method requires a non-null argument. Never pass this to real code.
     */
    @SuppressWarnings("null")
    @NonNull
    public static <T> T mockArg(T placeholder) {
        return placeholder;
    }

    public static void stubSchedule(TaskScheduler scheduler, Stubber behavior) {
        behavior.when(scheduler).schedule(mockArg(any(Runnable.class)), mockArg(any(Instant.class)));
    }
}
