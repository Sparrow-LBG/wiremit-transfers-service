package com.wayne.transfers;

import org.springframework.boot.SpringApplication;

public class TestTransfersApplication {

	public static void main(String[] args) {
		SpringApplication.from(TransfersApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
