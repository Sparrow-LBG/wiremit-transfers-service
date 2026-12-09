package com.wayne.transfers;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

// sql/schema.sql is the only copy of the schema; Postgres runs it when the container first starts.
// The path is relative to the project root, which is where Maven runs the tests.
@TestConfiguration(proxyBeanMethods = false)
class TestcontainersConfiguration {

	@Bean
	@ServiceConnection
	PostgreSQLContainer postgresContainer() {
		return new PostgreSQLContainer(DockerImageName.parse("postgres:16-alpine"))
				.withCopyFileToContainer(MountableFile.forHostPath("sql/schema.sql"),
						"/docker-entrypoint-initdb.d/schema.sql");
	}

}
