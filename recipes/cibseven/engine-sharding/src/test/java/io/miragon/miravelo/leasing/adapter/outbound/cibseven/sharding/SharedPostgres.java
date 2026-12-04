package io.miragon.miravelo.leasing.adapter.outbound.cibseven.sharding;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

final class SharedPostgres {

    private static final Path COMPOSE_FILE = Path.of("stack/docker-compose.yml");
    private static final Path INIT_SCRIPT = Path.of("stack/postgres/init.sql");
    private static final PostgreSQLContainer CONTAINER = start();

    private SharedPostgres() {
    }

    static String address() {
        return CONTAINER.getHost() + ":" + CONTAINER.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT);
    }

    static JdbcTemplate database(String databaseName) {
        String url = "jdbc:postgresql://" + address() + "/" + databaseName;
        return new JdbcTemplate(new DriverManagerDataSource(url, CONTAINER.getUsername(), CONTAINER.getPassword()));
    }

    private static PostgreSQLContainer start() {
        PostgreSQLContainer container = new PostgreSQLContainer(
                DockerImageName.parse(imageOfComposeStack()).asCompatibleSubstituteFor("postgres"))
                .withDatabaseName("miravelo")
                .withUsername("miravelo")
                .withPassword("miravelo")
                .withCopyFileToContainer(MountableFile.forHostPath(INIT_SCRIPT), "/docker-entrypoint-initdb.d/init.sql");
        container.start();
        return container;
    }

    private static String imageOfComposeStack() {
        try {
            return Files.readAllLines(COMPOSE_FILE).stream()
                    .map(String::strip)
                    .filter(line -> line.startsWith("image:"))
                    .map(line -> line.substring("image:".length()).strip())
                    .findFirst()
                    .orElseThrow();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
