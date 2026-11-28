package ru.linkshortener;

import java.awt.Desktop;
import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class Main {

    private Main() {}

    public static void main(String[] args) throws IOException {
        AppConfig config;
        try (InputStream in = args.length > 0
                ? new FileInputStream(args[0])
                : Main.class.getResourceAsStream("/application.properties")) {
            config = AppConfig.load(in);
        }

        PrintWriter out = new PrintWriter(System.out, true, StandardCharsets.UTF_8);
        LinkService service =
                new LinkService(config, Instant::now, LinkService.randomCodes(config.codeLength()), out::println);
        ScheduledExecutorService cleanup = startCleanup(service, config);
        try {
            new Cli(service, uri -> Desktop.getDesktop().browse(uri), out, config.baseUrl())
                    .run(new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8)));
        } finally {
            cleanup.shutdownNow();
        }
    }

    static ScheduledExecutorService startCleanup(LinkService service, AppConfig config) {
        ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "link-cleanup");
            thread.setDaemon(true);
            return thread;
        });
        long period = config.cleanupInterval().toMillis();
        executor.scheduleAtFixedRate(service::removeExpired, period, period, TimeUnit.MILLISECONDS);
        return executor;
    }
}
