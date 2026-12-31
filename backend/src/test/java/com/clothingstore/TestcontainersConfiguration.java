package com.clothingstore;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** Keep the image versions in step with compose.yaml. */
@TestConfiguration(proxyBeanMethods = false)
class TestcontainersConfiguration {

    private static final DockerImageName POSTGRES = DockerImageName.parse("postgres:18.7-alpine");
    private static final DockerImageName S3 = DockerImageName.parse("adobe/s3mock:5.2.3");
    private static final String BUCKET = "test-images";

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer(POSTGRES);
    }

    @Bean
    GenericContainer<?> s3Container() {
        return new GenericContainer<>(S3)
                .withExposedPorts(9090)
                .withEnv("COM_ADOBE_TESTING_S3MOCK_STORE_INITIAL_BUCKETS", BUCKET)
                .waitingFor(Wait.forHttp("/" + BUCKET).forPort(9090));
    }

    @Bean
    DynamicPropertyRegistrar imageStorageSettings(GenericContainer<?> s3Container) {
        return registry -> {
            registry.add(
                    "store.images.endpoint",
                    () -> "http://" + s3Container.getHost() + ":" + s3Container.getMappedPort(9090));
            registry.add("store.images.bucket", () -> BUCKET);
            registry.add("store.images.region", () -> "ap-south-1");
            registry.add("store.images.access-key", () -> "test");
            registry.add("store.images.secret-key", () -> "test");
        };
    }
}
