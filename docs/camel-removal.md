# Removing Apache Camel from antu

Camel was removed in `f9cb18f6` (#933). The general method, the patterns and the pitfalls shared by every
RoR migration off Camel are in the RFC [entur/ror-tasks#48](https://github.com/entur/ror-tasks/issues/48)
(Entur internal). This file keeps only what is specific to antu: how its pipeline coordinates, what it
changed on purpose, how to operate it, and what is still open.

## The shape of it

A validation is a chain of jobs on one queue. Each step ends by putting the next job on `AntuJobQueue`, and
any pod picks it up. There is no orchestrator and no shared in-memory state.

```
marduk/kakka ──▶ AntuNetexValidationQueue ──▶ ValidationRequestConsumer ──▶ ValidationInitializer
                                                  (report id, STARTED, SPLIT)
                                                            │
    ┌──────────────────────  AntuJobQueue, every pod  ◀──────┘
    ▼
 SplitDataset       → DatasetSplitter: archive into Redis, one ValidateFile per common file
 ValidateFile       → NetexFileValidator: validate, store the report, arrive at the barriers
 CreateLineFileJobs → DatasetSplitter: queue the line files
 AggregateReports   → ReportAggregator: merge the per-file reports
 ValidateDataset    → DatasetValidator: cross-file validators
 CompleteValidation → ValidationCompleter: publish, notify, clean up
    │
    ▼
 AntuNetexValidationStatusQueue ──▶ marduk/kakka
```

Two barriers in Redis (`ValidationBarrier`) replace the Camel aggregator:

- **`COMMON_FILES_VALIDATED`**: no line file is validated until every common file is.
- **`REPORTS_WRITTEN`**: no merge until every file has produced a report.

Common files are queued in reverse name order, which puts `_stops.xml` ahead of `_shared_data.xml`, but
delivery order is not publish order: on a 24 common file dataset across ten pods the file queued first
finished last. Three multi-common-file datasets still validated clean. The barrier is the only ordering
guarantee.

## Where the guards are

The RFC's *Distributed correctness* rules, as applied here. Read them before changing `pipeline/` or
`leader/`.

| Class | Window | Guard |
| --- | --- | --- |
| `ValidationBarrier` | several pods see a full arrival set at once | `setIfAbsent` on `..._passed` before reading the set; released on `Throwable` (`RedisClaim`) |
| `ValidationCompleter` | two deliveries both find the published marker missing | GCS `.status` marker first, then the `COMPLETING_<reportId>` claim |
| `ReportAggregator` | a redelivery reads reports the first delivery cleaned up as lost | concludes through `ValidationCompleter.abandon`, same guards |
| `StalledValidationSweeper` | progress recorded between snapshot and conclusion, or a stale local cache | concludes through `abandon`; its re-read is a local-cache `get` and narrows nothing |
| `recordProgress` | a clean-up between read and write | `replace`, not `put` |

`ok`, `failed` and `timeout` all leave through `ValidationCompleter`. `timeout` means antu could not
validate; `failed` means the dataset is invalid. marduk maps `timeout` to `JobEvent.State.TIMEOUT`.

The leader (`RedisLeaseLeaderElection`, key `ANTU_LEADER`, plain string) only decides when caches refresh,
runs the stop place changelog consumer and sweeps stalled validations. No barrier or validation step needs
it. The changelog consumer is stood down on `LeadershipLostEvent`.

## What stayed identical

The wire: every PubSub attribute name, the `JOB_TYPE` values, the status strings, the file-name list in the
message body, the report JSON, and `reports/<referential>/validation-report-<id>.json` plus `.status`. The
path component is the **referential** (`rb_flb`), not the codespace, as the REST path variable's name
suggests. `AGGREGATE_COMMON_FILES` was renamed to `CREATE_LINE_FILE_JOBS` with the old literal frozen.
`WireContractTest` pins all of it with literals; `ValidationStateSerializationTest` couples the shape of
`ValidationState` to the cache name `validationProgressCache.v2`.

## Deliberate behaviour changes

- **A stalled validation ends in `timeout`** after 30 minutes without progress, instead of never ending.
  `NetexValidatorsRunner` reports progress every 10 s for up to 180 notifications, so the threshold must
  stay at or above half an hour.
- **A per-file report missing at merge time ends the validation as `timeout`** rather than publishing a
  report that looks complete.
- **No in-process retry**, as before: the deployed ConfigMap had `antu.camel.redelivery.max=0`.
- **A failed hand-off at the start abandons its own state.** The redelivery derives a new report id from
  the clock, so `ValidationInitializer` drops the first id's state rather than leave it for the sweeper.
  The client sees a second STARTED.
- **Concurrency is set per subscription** (`executor-threads`, `max-outstanding-element-count`), because
  `antu.netex.job.consumers` alone no longer bounds it.
- **The Swagger endpoints are gone**, and so is the false `Content-Encoding: gzip` on the report endpoint;
  real compression comes from `server.compression`.
- **Logging** renders `reportId` and `fileName` from the MDC. `jsonPayload.codespace` still carries the
  referential, which saved queries and the runbook depend on.
- **Nothing calls the Kubernetes API.**

## Operating it

| Property | Default | What it does |
| --- | --- | --- |
| `antu.netex.job.consumers` | 1 | Validations per pod; bounds heap. Scale out on pods |
| `antu.leader.lease.seconds` / `antu.leader.heartbeat.millis` | 30 / 10000 | Redis lease and renewal interval |
| `antu.validation.stalled.after.millis` | 1800000 | Inactivity before a validation is given up on |
| `antu.validation.sweep.millis` | 300000 | Sweep interval, on the leader |
| `antu.shutdown.drain.timeout.seconds` | 150 | Drain, against `terminationGracePeriodSeconds: 180` minus the subscriber close |
| `antu.stop.refresh.cron` | `0 0 1,14 * * *` | Stop place cache refresh; `-` disables. Unquoted in the ConfigMap |
| `antu.organisation.refresh.millis` | 1800000 | Organisation alias refresh |
| `spring.task.scheduling.pool.size` | 5 | One thread per `@Scheduled` method; reaches the scheduler only through `SchedulingConfig` |

Redis keys: `ANTU_LEADER`, `BARRIER_<STAGE>_<reportId>` and `..._passed`, `COMPLETING_<reportId>`,
`TEMPORARY_FILE_<reportId>_*`, and the report-scoped caches. All carry a TTL **except** the fields inside
the `RLocalCachedMap`s, which stay until `cleanUp` removes them.

JVM options live in `values.yaml` as `jvm.args`, where the `docker-smoke` CI job reads them. The chart
writes them to an argument file that the image gives to `java`. `--sun-misc-unsafe-memory-access=allow` is load-bearing: `ValidationState` is a Kryo-serialized
POJO.

The HPA scales on `AntuJobQueue` backlog (5 per pod) and CPU (70 %), up at once and down two pods a minute
after five minutes. The earlier thresholds (`0.1`, `10`) asked for `maxReplicas` on any activity.

A failed stop place prime logs `System error` and recovers at the next scheduled refresh; it does not queue a
retry, because a permanent failure would redeliver forever. An empty stop place cache fails good datasets.

## Cleanup status

Done: `rbac.yaml` (`b5464f46`), the aggregation topics in terraform (#984). Left:

- the `KEPT FOR THE CAMEL-REMOVAL RELEASE ONLY` block in `helm/antu/templates/configmap.yaml`, and the
  `kubernetes` and `stopPlaceCacheRefreshQuartzTrigger` values it renders;
- the orphaned `validationProgressCache` hash in Redis, from before `.v2`;
- the old `antu-leaders-lock*` Lease objects, if they have not expired.

## Known open

1. Barrier and completion claims are not owner-tracked: a pod killed between claim and publish leaves the
   claim held until the sweep concludes the validation as `timeout`.
2. A pod demoted by one heartbeat exception cannot retake its own live lease; it waits for expiry.
3. `ValidationState` is read-modify-write over an `RLocalCachedMap`, so `hasErrorInCommonFile` set on one
   pod can be lost to a concurrent write on another. Consequence: line files validated that could have been
   skipped. The `RMap` view fix from `2d26c86f` applies.
4. Not set: `entur.pubsub.consumer.break-liveness-on-terminal-failure`, and no `Error` wrapping in the
   consumers.
5. No alert on `oldest_unacked_message_age` and no dead-letter topic on `AntuJobQueue`.
6. Not pinned by a test, confirmed by reverting each: `isLeader()`'s lease-deadline check,
   `recordProgress`'s conditional `replace`, `ValidationMdc`'s clear on entry.
7. Seven SonarCloud findings wait on a prettier-java upgrade (2.1.0 cannot parse unnamed variables or record
   patterns in switch labels; 2.6.8 can, at the cost of a 134-file reformat).
8. `ValidateFile` carries sentinel values for line files instead of being two records; `CompleteValidation`
   is a job type nothing submits.
