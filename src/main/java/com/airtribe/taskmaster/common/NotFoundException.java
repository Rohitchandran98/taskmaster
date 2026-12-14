package com.airtribe.taskmaster.common;

// 404, also used when the user isn't allowed to see the resource
public class NotFoundException extends RuntimeException {
    public NotFoundException(String message) {
        super(message);
    }
}
