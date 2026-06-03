# SEC EDGAR PTP Filing Monitor

Java 21 CLI for finding SEC EDGAR filings that mention `publicly traded partnership`
in 10-K, S-1, and 424B form families. Results are stored in SQLite and can be
exported to CSV.

## Setup

Use Java 21 and Maven. The project is tested with Temurin 21:

```bash
export JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home
```

SEC requires automated clients to declare a User-Agent. Copy the example config
and set a real contact value:

```bash
cp config/edgar.properties.example config/edgar.properties
```

Then edit `config/edgar.properties`:

```properties
sec.user_agent=Your Company Name admin@example.com
sec.rate_limit_per_second=8
```

If HTTPS calls fail because your local trust store is missing a certificate,
you can point the app at a PEM CA bundle:

```properties
sec.ca_bundle=/absolute/path/to/cacert.pem
```

If SEC returns `403 Forbidden`, check the logged response body:

- `<Code>AccessDenied</Code>` for a daily index usually means the requested
  daily index is not available yet, often because the date is today, a weekend,
  or a market holiday. The monitor skips that daily index and continues.
- `Request Rate Threshold Exceeded` means you should lower
  `sec.rate_limit_per_second` and wait before retrying.
- `Undeclared Automated Tool` means `sec.user_agent` should be a declared
  organization/contact value, for example
  `Example Company Name admin@example.com`.

## Commands

Initialize the database:

```bash
$JAVA_HOME/bin/java -jar target/sec-edgar-monitor.jar --db data/edgar.sqlite init-db
```

Backfill the most recent 5 calendar years:

```bash
$JAVA_HOME/bin/java -jar target/sec-edgar-monitor.jar --db data/edgar.sqlite --config config/edgar.properties backfill --years 5
```

Monitor a specific filing date:

```bash
$JAVA_HOME/bin/java -jar target/sec-edgar-monitor.jar --db data/edgar.sqlite --config config/edgar.properties monitor --date 2026-05-30
```

The app logs progress at `INFO` level by default, including SEC request URLs,
response status, byte counts, index parsing, filing scans, and matches. Use
`DEBUG` for skip/no-match details:

```bash
$JAVA_HOME/bin/java -jar target/sec-edgar-monitor.jar --db data/edgar.sqlite --config config/edgar.properties --log-level DEBUG monitor --date 2026-05-30
```

Export flagged companies:

```bash
$JAVA_HOME/bin/java -jar target/sec-edgar-monitor.jar --db data/edgar.sqlite export --output flagged_companies.csv
```

## Output Fields

The CSV includes CIK, entity name, best-effort CUSIP, legal entity type,
`issues_k1`, `partnership`, first and last matched filing dates, latest matched
form type, archive URL, and evidence snippet.

CUSIP, legal entity type, K-1 status, and partnership status are evidence-backed
best-effort fields. Unknown values are left empty rather than filtering out the
company.

## Tests

```bash
JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home mvn test
JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home mvn package
```
