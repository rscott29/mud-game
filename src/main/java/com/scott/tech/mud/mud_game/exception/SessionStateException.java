package com.scott.tech.mud.mud_game.exception;

/**
 * Thrown when a {@link com.scott.tech.mud.mud_game.session.GameSession} is asked
 * to transition to a state that is not valid from its current state — for example,
 * trying to transition out of the terminal {@code DISCONNECTED} state.
 */
public class SessionStateException extends GameException {
    @java.io.Serial
    private static final long serialVersionUID = 1L;

    public SessionStateException(String message) {
        super(message);
    }
}
