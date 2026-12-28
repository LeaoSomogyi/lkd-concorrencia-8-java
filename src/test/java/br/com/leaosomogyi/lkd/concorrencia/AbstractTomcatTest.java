package br.com.leaosomogyi.lkd.concorrencia;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;

import com.jayway.jsonpath.JsonPath;

import br.com.leaosomogyi.lkd.concorrencia.domain.Product;
import br.com.leaosomogyi.lkd.concorrencia.support.Burst;

/**
 * Base dos testes em que a THREAD importa: um Tomcat de verdade, numa porta livre, e o cliente HTTP do JDK. O pool do Tomcat fica
 * com 2 threads, para o limite dele aparecer com 6 requisições em vez de 200.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
abstract class AbstractTomcatTest extends AbstractFakeRepositoryTest {

    static final String TWO_THREADS = "server.tomcat.threads.max=2";
    static final String TWO_SPARE_THREADS = "server.tomcat.threads.min-spare=2";

    private static final HttpClient CLIENT = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @Value("${local.server.port}")
    int port;

    HttpResponse<String> get(String path, Duration timeout) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).timeout(timeout).build();
        return CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }

    <T> T read(String path, String jsonPath) throws IOException, InterruptedException {
        return JsonPath.read(get(path, Duration.ofSeconds(30)).body(), jsonPath);
    }

    String insertProduct() {
        return REPOSITORY.insert(new Product("Teclado", "KB-001", new BigDecimal("199.90"), 10)).getId();
    }

    /** Quanto demoram, juntas, seis requisições que só esperam 200 ms cada. */
    long millisForSixAvailabilities() throws Exception {
        String path = "/api/products/" + insertProduct() + "/availability";
        read(path, "$.stock"); // aquece
        long start = System.nanoTime();
        Burst.of(6, () -> read(path, "$.stock"));
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    }
}
