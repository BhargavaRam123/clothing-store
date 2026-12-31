package com.clothingstore;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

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

    /** The same stand-in as in compose.yaml. */
    @Bean
    GenericContainer<?> razorpayContainer() {
        return new GenericContainer<>(DockerImageName.parse("node:26-alpine"))
                .withExposedPorts(9091)
                .withEnv("KEY_ID", "rzp_test_it")
                .withEnv("KEY_SECRET", "it-key-secret")
                .withEnv("WEBHOOK_SECRET", "it-webhook-secret")
                .withCopyFileToContainer(MountableFile.forHostPath("../dev/razorpay/server.mjs"), "/app/server.mjs")
                .withCommand("node", "/app/server.mjs")
                .waitingFor(Wait.forHttp("/health").forPort(9091));
    }

    /** The same stand-in as in compose.yaml. */
    @Bean
    GenericContainer<?> googleContainer() {
        return new GenericContainer<>(DockerImageName.parse("node:26-alpine"))
                .withExposedPorts(9092)
                .withEnv("CLIENT_ID", "it-client")
                .withEnv("CLIENT_SECRET", "it-client-secret")
                .withCopyFileToContainer(MountableFile.forHostPath("../dev/google/server.mjs"), "/app/server.mjs")
                .withCommand("node", "/app/server.mjs")
                .waitingFor(Wait.forHttp("/health").forPort(9092));
    }

    @Bean
    DynamicPropertyRegistrar googleSettings(@Qualifier("googleContainer") GenericContainer<?> google) {
        return registry -> {
            var base = "http://" + google.getHost() + ":" + google.getMappedPort(9092);
            registry.add("store.google.client-id", () -> "it-client");
            registry.add("store.google.client-secret", () -> "it-client-secret");
            registry.add("store.google.authorization-uri", () -> base + "/authorize");
            registry.add("store.google.token-uri", () -> base + "/token");
            registry.add("store.google.keys-uri", () -> base + "/certs");
        };
    }

    @Bean
    DynamicPropertyRegistrar razorpaySettings(GenericContainer<?> razorpayContainer) {
        return registry -> {
            registry.add(
                    "store.payments.razorpay.base-url",
                    () -> "http://" + razorpayContainer.getHost() + ":" + razorpayContainer.getMappedPort(9091));
            registry.add("store.payments.razorpay.key-id", () -> "rzp_test_it");
            registry.add("store.payments.razorpay.key-secret", () -> "it-key-secret");
            registry.add("store.payments.razorpay.webhook-secret", () -> "it-webhook-secret");
        };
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
