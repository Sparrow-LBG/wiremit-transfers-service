package com.wayne.transfers;

// The message is sent to the client, so it must not contain internal details.
public class NotFoundException extends RuntimeException {

	public NotFoundException(String message) {
		super(message);
	}

}
