# Code walkthrough

The best place to start is `RegistryHttpTest`. Read the three-stage review test, then trace a request from `RegistryApi` through `RegistryService` to the schema.

## Why this design?

1. **Re-running a migration should not quietly change data.** The same normalized sample code and lot is an unchanged row. A different lot for an existing sample is a conflict. Conflicting data cannot partially update the registry. A migration operator can reconcile the source and retry rather than cleaning up half a batch.
2. **A reviewer acts on the version they saw.** The request supplies that version. The service rejects already-stale requests, and Hibernate's versioned update also handles a second writer who arrives after the first check. A database constraint permits only one event per sample version.
3. **Keep the history and the decision in one transaction.** The service flushes the sample update to obtain the version it actually stored. If creating the event fails, the state update rolls back. Flushing is not committing.
4. **Reporting belongs close to the data.** The status report groups in the database; list reads are paginated. If reporting grows, first inspect the query plan and actual operator needs instead of adding a cache by default.

## A useful next exercise

Add a batch dry-run that reports each proposed insert or conflict without writing. Share validation rules with the write path, then explain why successful validation still does not guarantee the subsequent write under concurrency.

A second useful exercise is adding an authenticated actor to each event. Decide how to handle corrections without rewriting history. For a real lab, ask an operator what decisions must be reversible, who can approve them, and what traceability their workflow actually requires.
