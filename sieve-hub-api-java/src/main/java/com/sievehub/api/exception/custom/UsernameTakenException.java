package com.sievehub.api.exception.custom;

public class UsernameTakenException extends RuntimeException {

    public UsernameTakenException() {
        super("The username is already taken");
    }
}
