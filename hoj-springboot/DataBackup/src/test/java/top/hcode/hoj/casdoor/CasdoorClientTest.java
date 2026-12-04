package top.hcode.hoj.casdoor;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import top.hcode.hoj.config.CasdoorProperties;
import top.hcode.hoj.manager.oj.CasdoorClient;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;

class CasdoorClientTest {
    @Test
    void exchangesCodeWithPkceAndChecksIssuerAudienceOrganizationAndBlockedState() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        CasdoorProperties config = new CasdoorProperties();
        config.setEndpoint("http://127.0.0.1:" + server.getAddress().getPort());
        config.setIssuer(config.getEndpoint()); config.setClientId("client"); config.setClientSecret("secret");
        AtomicReference<String> owner = new AtomicReference<>("broj");
        AtomicReference<String> audience = new AtomicReference<>("client");
        AtomicReference<Boolean> blocked = new AtomicReference<>(false);
        AtomicReference<String> form = new AtomicReference<>();
        server.createContext("/", exchange -> {
            String body;
            if (exchange.getRequestURI().getPath().endsWith("access_token")) {
                form.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                body = "{\"access_token\":\"opaque-test-token\"}";
            } else if (exchange.getRequestURI().getPath().endsWith("userinfo")) {
                body = "{\"iss\":\"" + config.getIssuer() + "\",\"aud\":\"" + audience.get() + "\",\"sub\":\"subject\"}";
            } else {
                body = "{\"status\":\"ok\",\"data\":{\"id\":\"subject\",\"owner\":\"" + owner.get() + "\",\"isForbidden\":" + blocked.get() + "}}";
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes); exchange.close();
        });
        server.start();
        try {
            CasdoorClient client = new CasdoorClient(config);
            assertEquals("subject", client.authenticate("code+value", "verifier").getStr("sub"));
            assertTrue(form.get().contains("code_verifier=verifier"));
            assertTrue(form.get().contains("code=code%2Bvalue"));
            audience.set("other-app"); assertThrows(Exception.class, () -> client.authenticate("c", "v"));
            audience.set("client"); owner.set("built-in"); assertThrows(Exception.class, () -> client.authenticate("c", "v"));
            owner.set("broj"); blocked.set(true); assertThrows(Exception.class, () -> client.authenticate("c", "v"));
        } finally { server.stop(0); }
    }
}
