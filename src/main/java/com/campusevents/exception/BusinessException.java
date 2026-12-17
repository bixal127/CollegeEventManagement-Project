package com.campusevents.exception;

/** A rule of the system was broken (e.g. event full, venue already booked). The message is shown to the user. */
public class BusinessException extends RuntimeException {

    public BusinessException(String message) {
        super(message);
    }
}
