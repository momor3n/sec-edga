package com.sec_edgar_monitor.cli;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import com.sec_edgar_monitor.config.AppConfig;
import com.sec_edgar_monitor.pipeline.Pipeline;
import com.sec_edgar_monitor.sec.SecClient;
import com.sec_edgar_monitor.storage.EdgarStore;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        System.exit(run(args));
    }

    public static int run(String[] argv) {
        try {
            Arguments args = Arguments.parse(argv);
            configureLogging(args.logLevel);
            EdgarStore store = new EdgarStore(args.db);

            switch (args.command) {
                case "init-db" -> {
                    store.initialize();
                    System.out.println("initialized " + args.db);
                    return 0;
                }
                case "export" -> {
                    store.initialize();
                    store.exportFlaggedCompanies(args.output);
                    System.out.println("exported " + args.output);
                    return 0;
                }
                case "backfill", "monitor" -> {
                    Map<String, String> properties = AppConfig.loadProperties(args.config);
                    SecClient client = new SecClient(
                            AppConfig.requireUserAgent(properties),
                            AppConfig.rateLimitPerSecond(properties),
                            AppConfig.caBundle(properties)
                    );
                    int count;
                    if (args.command.equals("backfill")) {
                        count = Pipeline.runBackfill(store, client, args.years, null, args.rescan);
                    } else if (args.date != null) {
                        count = Pipeline.runMonitor(store, client, args.date, args.rescan);
                    } else {
                        count = Pipeline.runRecentDailyMonitor(store, client, args.days, null, args.rescan);
                    }
                    System.out.println("scanned " + count + " filings");
                    return 0;
                }
                default -> throw new IllegalArgumentException("unknown command");
            }
        } catch (Exception error) {
            System.err.println(error.getMessage());
            return 1;
        }
    }

    public static void configureLogging(String levelName) {
        Level level = Level.toLevel(levelName.toUpperCase(), null);
        if (level == null) {
            throw new IllegalArgumentException("Invalid log level: " + levelName);
        }
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        context.getLogger("ROOT").setLevel(level);
    }

    private record Arguments(
            Path db,
            Path config,
            String logLevel,
            String command,
            int years,
            boolean rescan,
            LocalDate date,
            int days,
            Path output
    ) {
        static Arguments parse(String[] argv) {
            Path db = Path.of("data/edgar.sqlite");
            Path config = Path.of(AppConfig.DEFAULT_CONFIG_PATH);
            String logLevel = "INFO";
            List<String> tokens = new ArrayList<>(List.of(argv));
            int i = 0;
            while (i < tokens.size()) {
                String token = tokens.get(i);
                if (!token.startsWith("--")) {
                    break;
                }
                switch (token) {
                    case "--db" -> db = Path.of(value(tokens, ++i, token));
                    case "--config" -> config = Path.of(value(tokens, ++i, token));
                    case "--log-level" -> logLevel = value(tokens, ++i, token);
                    default -> throw new IllegalArgumentException("unknown option: " + token);
                }
                i++;
            }
            if (i >= tokens.size()) {
                throw new IllegalArgumentException("command is required");
            }
            String command = tokens.get(i++);
            int years = 5;
            boolean rescan = false;
            LocalDate date = null;
            int days = 2;
            Path output = Path.of("flagged_companies.csv");
            while (i < tokens.size()) {
                String token = tokens.get(i++);
                switch (token) {
                    case "--years" -> years = Integer.parseInt(value(tokens, i++, token));
                    case "--rescan" -> rescan = true;
                    case "--date" -> date = LocalDate.parse(value(tokens, i++, token));
                    case "--days" -> days = Integer.parseInt(value(tokens, i++, token));
                    case "--output" -> output = Path.of(value(tokens, i++, token));
                    default -> throw new IllegalArgumentException("unknown option: " + token);
                }
            }
            if (!List.of("init-db", "export", "backfill", "monitor").contains(command)) {
                throw new IllegalArgumentException("unknown command: " + command);
            }
            return new Arguments(db, config, logLevel, command, years, rescan, date, days, output);
        }

        private static String value(List<String> tokens, int index, String option) {
            if (index >= tokens.size()) {
                throw new IllegalArgumentException(option + " requires a value");
            }
            return tokens.get(index);
        }
    }
}
