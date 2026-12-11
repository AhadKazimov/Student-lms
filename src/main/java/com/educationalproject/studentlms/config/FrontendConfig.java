package com.educationalproject.studentlms.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

import java.io.IOException;

/**
 * Serves the built React app (copied into classpath:/static/ by the Maven build).
 * Files that exist are served as they are. Any other path without a file extension, outside the API
 * and the API docs, gets index.html, so that reloading a page such as /courses/1 opens the app and
 * React Router shows the right screen. Unknown API paths and missing files still answer 404.
 */
@Configuration
public class FrontendConfig implements WebMvcConfigurer {

    private static final String INDEX = "static/index.html";

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/**")
                .addResourceLocations("classpath:/static/")
                .resourceChain(true)
                .addResolver(new PathResourceResolver() {
                    @Override
                    protected Resource getResource(String resourcePath, Resource location) throws IOException {
                        Resource file = location.createRelative(resourcePath);
                        if (file.exists() && file.isReadable()) {
                            return file;
                        }
                        if (!isAppRoute(resourcePath)) {
                            return null;
                        }
                        Resource index = new ClassPathResource(INDEX);
                        return index.exists() ? index : null;
                    }
                });
    }

    /** A screen of the app (e.g. "courses/1"), as opposed to the API, the docs or a missing file. */
    public static boolean isAppRoute(String path) {
        if (path.startsWith("api/") || path.equals("api") || path.startsWith("v3/") || path.startsWith("swagger-ui")) {
            return false;
        }
        String last = path.substring(path.lastIndexOf('/') + 1);
        return !last.contains(".");
    }
}
