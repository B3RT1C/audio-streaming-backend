package net.b3rt1c.music_streaming_backend;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import com.intuit.karate.Results;
import com.intuit.karate.Runner;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "spring.datasource.url=jdbc:h2:mem:karate;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
            "app.storage.dir=target/karate-storage",
            "app.import.dir=target/karate-import"
        })
class ApiSmokeKarateTest {

    @LocalServerPort
    private int port;

    @Test
    void apiSmoke() {
        Results results = Runner.path("classpath:karate/smoke.feature")
                .systemProperty("baseUrl", "http://127.0.0.1:" + port)
                .parallel(1);
        assertEquals(0, results.getFailCount(), results.getErrorMessages());
    }
}
