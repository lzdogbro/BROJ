package top.hcode.hoj.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import jakarta.annotation.PostConstruct;
import java.net.URI;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "hoj.casdoor")
public class CasdoorProperties {
    private boolean enabled = false;
    private String endpoint = "http://localhost:8000";
    private String issuer = "http://localhost:8000";
    private String clientId = "";
    private String clientSecret = "";
    private String organization = "broj";
    private String application = "broj";
    private String redirectUri = "http://localhost:8066/auth/callback";
    private String dogtiRedirectUri = "http://localhost:8070/auth/callback";
    private boolean autoProvision = false;
    // Explicit local Docker transport opt-in; browser-facing URLs still require TLS/loopback.
    private boolean allowInsecureEndpoint = false;

    @PostConstruct
    public void validate() {
        if (!enabled) return;
        if (clientId.isBlank() || clientSecret.isBlank() || organization.isBlank())
            throw new IllegalStateException("Casdoor client credentials and organization are required");
        String[] urls = {endpoint, issuer, redirectUri, dogtiRedirectUri};
        for (int index = 0; index < urls.length; index++) {
            String value = urls[index];
            URI uri = URI.create(value);
            boolean loopback = "localhost".equals(uri.getHost()) || "127.0.0.1".equals(uri.getHost());
            if (uri.getHost() == null || uri.getUserInfo() != null || uri.getFragment() != null
                    || uri.getQuery() != null || !("https".equals(uri.getScheme())
                    || ("http".equals(uri.getScheme()) && (loopback || (allowInsecureEndpoint && index == 0)))))
                throw new IllegalStateException("Casdoor URLs require HTTPS (HTTP allowed on loopback only)");
        }
    }
}
