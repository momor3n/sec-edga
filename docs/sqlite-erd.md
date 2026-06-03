# SQLite ERD

```mermaid
erDiagram
    COMPANIES ||--o{ FILINGS : "cik"
    FILINGS ||--o| MATCHES : "id = filing_id"

    COMPANIES {
        TEXT cik PK
        TEXT entity_name
        TEXT cusip
        TEXT legal_entity_type
        INTEGER issues_k1
        INTEGER partnership
        TEXT first_filed_date
        TEXT last_filed_date
    }

    FILINGS {
        INTEGER id PK
        TEXT accession_number UK
        TEXT cik
        TEXT company_name
        TEXT form_type
        TEXT filed_date
        TEXT filename
        TEXT archive_url
        TEXT scanned_at
        INTEGER matched
    }

    MATCHES {
        INTEGER id PK
        INTEGER filing_id FK_UK
        TEXT phrase
        TEXT snippet
        TEXT cusip
        TEXT legal_entity_type
        INTEGER issues_k1
        INTEGER partnership
    }
```

## Relationships

- `matches.filing_id -> filings.id` is the only explicit SQLite foreign key.
- `matches.filing_id` is unique, so each filing can have at most one match row.
- `filings.cik -> companies.cik` is an application-level relationship used by report queries, but it is not currently enforced as a SQLite foreign key.
- `filings.accession_number` is unique and is used for idempotent rescans.

## Notes

- Boolean values are stored as SQLite integers: `0` for false and `1` for true.
- Dates are stored as ISO text after parsing SEC index dates.
- `companies` stores the best evidence-backed company-level rollup from matched filings.
