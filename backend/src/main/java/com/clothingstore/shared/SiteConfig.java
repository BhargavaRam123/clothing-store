package com.clothingstore.shared;

import java.io.IOException;
import java.time.Duration;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

/** Serves the Angular site, which the Docker build places in the "static" folder. */
@Configuration(proxyBeanMethods = false)
class SiteConfig implements WebMvcConfigurer {

    private static final String FILES = "classpath:/static/";

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // Angular puts a fingerprint in these names, so a changed file always has a new name.
        registry.addResourceHandler("/*.js", "/*.css", "/media/**")
                .addResourceLocations(FILES, FILES + "media/")
                .setCacheControl(
                        CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
        registry.addResourceHandler("/**")
                .addResourceLocations(FILES)
                .setCacheControl(CacheControl.noCache())
                .resourceChain(true)
                .addResolver(new PageResolver());
    }

    /** Pages such as /products/linen-shirt exist only inside Angular, so they all get its start page. */
    private static final class PageResolver extends PathResourceResolver {

        @Override
        protected Resource getResource(String path, Resource location) throws IOException {
            var file = super.getResource(path, location);
            var isPage = !path.contains(".") && !path.startsWith("api") && !path.startsWith("v3/");
            return file == null && isPage ? super.getResource("index.html", location) : file;
        }
    }
}
