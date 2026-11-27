package com.sievehub.api.auth;

public class UsernameTakenException extends RuntimeException {

    public UsernameTakenException() {
        super("The username is already taken");
    }
}
