package com.wayne.transfers;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@OpenAPIDefinition(info = @Info(title = "Transfers API",
		description = "Customers send USD to saved recipients."))
@SpringBootApplication
@ConfigurationPropertiesScan
public class TransfersApplication {

	public static void main(String[] args) {
		SpringApplication.run(TransfersApplication.class, args);
	}

}
