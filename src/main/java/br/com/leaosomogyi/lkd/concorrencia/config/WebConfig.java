package br.com.leaosomogyi.lkd.concorrencia.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import br.com.leaosomogyi.lkd.concorrencia.web.ApiKeyInterceptor;
import br.com.leaosomogyi.lkd.concorrencia.web.ExportLimitInterceptor;

/**
 * Registro do {@link ApiKeyInterceptor} em {@code /api/products/**} (ele mesmo decide: só POST/PUT/DELETE exigem a
 * chave). {@code /health}, {@code /swagger*} e {@code /openapi/**} ficam livres.
 * <p>
 * O {@link ExportLimitInterceptor} vale para uma rota só: no .NET, é o {@code [EnableRateLimiting("export")]} na action.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AppProperties.class)
public class WebConfig implements WebMvcConfigurer {

    private final ApiKeyInterceptor apiKeyInterceptor;
    private final ExportLimitInterceptor exportLimitInterceptor;

    public WebConfig(ApiKeyInterceptor apiKeyInterceptor, ExportLimitInterceptor exportLimitInterceptor) {
        this.apiKeyInterceptor = apiKeyInterceptor;
        this.exportLimitInterceptor = exportLimitInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(apiKeyInterceptor).addPathPatterns("/api/products/**");
        registry.addInterceptor(exportLimitInterceptor).addPathPatterns("/api/products/export");
    }
}
