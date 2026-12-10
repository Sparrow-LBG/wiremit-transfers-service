package com.wayne.transfers.exception;

// The message is sent to the client, so it must not contain internal details.
public class BadRequestException extends RuntimeException {

	public BadRequestException(String message) {
		super(message);
	}

}
