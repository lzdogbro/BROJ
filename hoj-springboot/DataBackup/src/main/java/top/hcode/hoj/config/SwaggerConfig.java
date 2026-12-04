package top.hcode.hoj.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * @Author: Himit_ZH
 * @Date: 2020/5/29 22:28
 * @Description: OpenAPI 3 文档（springdoc，替代旧版 springfox）
 */
@Configuration
@Profile({"dev", "test", "prod"}) // 开发/测试/生产均开放（文档接口按需由网关或网络层限制）
public class SwaggerConfig {
    @Bean
    public OpenAPI openAPI() {
        Contact contact = new Contact()
                .name("Himit_ZH")
                .url("https://docs.hdoi.cn")
                .email("372347736@qq.com");
        return new OpenAPI()
                .info(new Info()
                        .title("BROJ 后端 API 文档")
                        .description("BROJ - 菠萝 OJ 后端接口文档")
                        .version("v4.4")
                        .contact(contact)
                        .license(new License()
                                .name("MIT")
                                .url("http://www.apache.org/licenses/LICENSE-2.0")));
    }
}
