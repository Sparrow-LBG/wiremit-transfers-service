package com.wayne.transfers.exception;

// The message is sent to the client, so it must not contain internal details.
public class ConflictException extends RuntimeException {

	public ConflictException(String message) {
		super(message);
	}

}
