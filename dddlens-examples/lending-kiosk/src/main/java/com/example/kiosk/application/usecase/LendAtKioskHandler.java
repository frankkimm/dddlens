package com.example.kiosk.application.usecase;

import com.example.kiosk.application.port.in.LendAtKioskUseCase;
import com.example.kiosk.application.port.out.LendingPort;

/**
 * Lends a book through the lending service.
 */
public class LendAtKioskHandler implements LendAtKioskUseCase {

    private final LendingPort lending;

    /**
     * Creates the handler.
     *
     * @param lending the lending service
     */
    public LendAtKioskHandler(final LendingPort lending) {
        this.lending = lending;
    }

    @Override
    public void execute(final String isbn) {
        lending.lend(isbn);
    }
}
