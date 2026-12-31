import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/**
 * Stress test for a running local FitConnect. Run with: bash load-test.sh
 * To find how many people it can serve at once: bash load-test.sh users
 */
public class LoadTest {

    static final HttpClient HTTP = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(5)).build();
    static final String GATEWAY = env("GATEWAY_URL", "http://gateway:8080");
    static final String APP = env("APP_URL", "http://app:8080");
    static final String PROFILE = env("PROFILE_URL", "http://profile:8080");

    static int problems = 0;

    public static void main(String[] args) throws Exception {
        if (args.length > 0 && args[0].equals("users")) {
            findUserLimit();
            return;
        }
        System.out.println("1. Flood through the front door (the rate limiter should answer 429, never 5xx)");
        burst(GATEWAY, 3000, 100, true);

        System.out.println("\n2. The app itself, limiter bypassed: reading the timetable from the database");
        burst(APP, 500, 10, false); // warm up
        for (int users : new int[]{25, 100, 200, 400}) {
            burst(APP, 4000, users, false);
        }

        System.out.println("\n3. Overselling: 200 people want 20 seats at the same moment, 10 rounds");
        race();

        System.out.println("\n4. Still healthy afterwards?");
        burst(APP, 100, 5, false);

        System.out.println(problems == 0 ? "\nRESULT: PASS" : "\nRESULT: " + problems + " PROBLEM(S), see above");
    }

    static void burst(String base, int requests, int users, boolean limited) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/api/sessions")).timeout(Duration.ofSeconds(20)).build();
        Map<String, Integer> statuses = Collections.synchronizedMap(new TreeMap<>());
        List<Long> times = Collections.synchronizedList(new ArrayList<>());
        AtomicInteger next = new AtomicInteger();
        long start = System.nanoTime();
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int u = 0; u < users; u++) {
                pool.submit(() -> {
                    while (next.getAndIncrement() < requests) {
                        long begin = System.nanoTime();
                        try {
                            int status = HTTP.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
                            statuses.merge(String.valueOf(status), 1, Integer::sum);
                            if (status == 200) times.add((System.nanoTime() - begin) / 1_000_000);
                        } catch (Exception e) {
                            statuses.merge(e.getClass().getSimpleName(), 1, Integer::sum);
                        }
                    }
                });
            }
        }
        double seconds = (System.nanoTime() - start) / 1e9;
        Collections.sort(times);
        int ok = statuses.getOrDefault("200", 0);
        int expected = ok + (limited ? statuses.getOrDefault("429", 0) : 0);
        if (expected != requests) problems++;
        System.out.printf("   %d requests, %d at once: %.0f/s, %s, p50 %dms, p95 %dms, p99 %dms%n",
                requests, users, requests / seconds, statuses,
                percentile(times, 50), percentile(times, 95), percentile(times, 99));
    }

    /** Each user loads the timetable, pauses about 5 seconds, and does it again, for 40 seconds. */
    static void findUserLimit() throws Exception {
        System.out.println("How many people at once? Each pauses about 5 seconds between requests.");
        System.out.println("Stops at the first level with over 1% failures or 95% not answered within 1 second.");
        int best = 0;
        for (String level : env("LEVELS", "500,1000,2000,4000,8000,12000,16000").split(",")) {
            int users = Integer.parseInt(level.trim());
            if (!people(users, Integer.parseInt(env("SECONDS", "40")))) break;
            best = users;
        }
        System.out.println("\nRESULT: " + (best == 0 ? "the first level already failed" : "held " + best + " users at once"));
    }

    static boolean people(int users, int seconds) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(APP + "/api/sessions")).timeout(Duration.ofSeconds(10)).build();
        AtomicInteger sent = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();
        Map<String, Integer> errors = Collections.synchronizedMap(new TreeMap<>());
        List<Long> times = Collections.synchronizedList(new ArrayList<>());
        long end = System.nanoTime() + Duration.ofSeconds(seconds).toNanos();
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int u = 0; u < users; u++) {
                pool.submit(() -> {
                    var random = ThreadLocalRandom.current();
                    // Arrivals are spread out, as real visitors do not all click in the same instant.
                    Thread.sleep(random.nextLong(5000));
                    while (System.nanoTime() < end) {
                        long begin = System.nanoTime();
                        sent.incrementAndGet();
                        try {
                            int status = HTTP.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
                            if (status == 200) times.add((System.nanoTime() - begin) / 1_000_000);
                            else {
                                failed.incrementAndGet();
                                errors.merge(String.valueOf(status), 1, Integer::sum);
                            }
                        } catch (java.io.IOException e) {
                            failed.incrementAndGet();
                            errors.merge(e.getClass().getSimpleName(), 1, Integer::sum);
                        }
                        Thread.sleep(random.nextLong(4000, 6000));
                    }
                    return null;
                });
            }
        }
        Collections.sort(times);
        double failedPercent = 100.0 * failed.get() / Math.max(1, sent.get());
        long p95 = percentile(times, 95);
        boolean held = failedPercent <= 1 && p95 >= 0 && p95 <= 1000;
        System.out.printf("   %5d users: %d requests, %.0f/s, %.2f%% failed %s, p50 %dms, p95 %dms, p99 %dms  %s%n",
                users, sent.get(), sent.get() / (double) seconds, failedPercent, errors.isEmpty() ? "" : errors,
                percentile(times, 50), p95, percentile(times, 99), held ? "OK" : "TOO MUCH");
        return held;
    }

    static long percentile(List<Long> sorted, int p) {
        return sorted.isEmpty() ? -1 : sorted.get(Math.min(sorted.size() - 1, sorted.size() * p / 100));
    }

    static void race() throws Exception {
        String login = "{\"email\":\"" + env("ADMIN_EMAIL", "") + "\",\"password\":\"" + env("ADMIN_PASSWORD", "") + "\"}";
        var session = send(PROFILE + "/api/auth/login", login, null);
        var token = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(session.body());
        if (session.statusCode() != 200 || !token.find()) {
            problems++;
            System.out.println("   Could not log in as admin, status " + session.statusCode());
            return;
        }
        for (int round = 1; round <= 10; round++) {
            var result = send(APP + "/api/demo/race", "", token.group(1));
            boolean exact = result.body().contains("\"confirmed\":20,") && result.body().contains("\"seatsTaken\":20,");
            if (result.statusCode() != 200 || !exact) problems++;
            System.out.println("   round " + round + ": " + result.statusCode() + " " + result.body());
        }
    }

    static HttpResponse<String> send(String url, String body, String token) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        return HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}
