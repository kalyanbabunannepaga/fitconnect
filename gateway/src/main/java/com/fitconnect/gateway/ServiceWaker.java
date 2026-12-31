package com.fitconnect.gateway;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

/**
 * Calls the other services as soon as the gateway begins to start. On free hosting everything sleeps when it is
 * not used, and this way all of them wake up together instead of one after the other.
 */
@Component
public class ServiceWaker {

    private static final Logger log = LoggerFactory.getLogger(ServiceWaker.class);

    public ServiceWaker(@Value("${app.services}") List<String> services) {
        services.forEach(service -> Thread.startVirtualThread(() -> wake(service)));
    }

    private static void wake(String service) {
        try (HttpClient http = HttpClient.newHttpClient()) {
            http.send(HttpRequest.newBuilder(URI.create(service + "/actuator/health")).build(),
                    HttpResponse.BodyHandlers.discarding());
        } catch (IOException e) {
            log.info("{} is not up yet", service);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
