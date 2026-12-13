package dev.jcari.cues.setup;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Tells the setup page which site loaded the browser script. */
@Configuration
class ScriptRequests implements WebMvcConfigurer, HandlerInterceptor {

    private final SetupWatch watch;

    ScriptRequests(SetupWatch watch) {
        this.watch = watch;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/cues.js");
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        watch.scriptLoaded(request.getHeader(HttpHeaders.REFERER));
        return true;
    }
}
