# Antu

Antu validates NeTEx datasets against the NeTEx XML Schema and the
[Nordic NeTEx Profile](https://enturas.atlassian.net/wiki/spaces/PUBLIC/pages/728891481/Nordic+NeTEx+Profile).

It is the validation step of Entur's timetable import pipeline. [Marduk](https://github.com/entur/marduk)
orchestrates that pipeline and asks Antu for a validation at several stages.

# Data validation

## Outcome of a validation

Antu reports a status to the service that asked for the validation:

| Status | Meaning |
|---|---|
| `started` | Antu accepted the request and is validating the dataset. |
| `ok` | The validation finished and the report contains no entry of severity `ERROR` or `CRITICAL`. The report may contain `INFO` and `WARNING` entries. |
| `failed` | The validation finished and the report contains at least one `ERROR` or `CRITICAL` entry. The dataset is invalid. |
| `timeout` | Antu could not finish the validation. This says nothing about the dataset: it is a failure of Antu, not a finding. No report is published. |

Every finding is an entry in the validation report, with a rule code, a message, a location and one of four
severities:

| Severity | Effect |
|---|---|
| `INFO`, `WARNING` | Reported. The dataset is still valid. |
| `ERROR` | The dataset is invalid. |
| `CRITICAL` | The dataset is invalid. Used for XML Schema errors and unsupported NeTEx versions. |

Marduk continues with a dataset only when the status is `ok`. A dataset that is published has therefore passed
with no `ERROR` and no `CRITICAL` entry, but it may have warnings.

`timeout` is sent when a validation has made no progress for 30 minutes
(`antu.validation.stalled.after.millis`), or when intermediate results were lost before the report could be
assembled.

### Fail-fast validation

Validation stops early when it finds errors, so fixing the reported errors can reveal new ones:

1. Each file is first validated against the XML Schema. A schema error is `CRITICAL` (`XML_SCHEMA_ERROR`) and no
   other rule runs on that file. At most 100 schema errors are reported per file.
2. The XPath rules, the id rules and the reference rules run next. If any of them reports an `ERROR`, the
   remaining rules (those that need the object model of the file, such as passing times, speeds and distances)
   do not run on that file.
3. Common files (`_*.xml`) are validated before line files. If a common file has an error, line files are
   validated against the XML Schema only.
4. The [dataset-wide rules](#dataset-wide-rules) run only when no file has an error.

## XML Schema version

**Each file is validated against the XML Schema of the NeTEx version it declares**, not against the newest
one. The version is the first part of `PublicationDelivery/@version`: `1.15` in
`version="1.15:NO-NeTEx-networktimetable:1.5"`.

Schemas are available for NeTEx 1.04, 1.07, 1.08, 1.09, 1.10, 1.11, 1.12, 1.13, 1.14, 1.15, 1.16 and 2.0. They come from
[netex-java-model](https://github.com/entur/netex-java-model). Whether NeTEx 2.0 is accepted depends on the
environment, see [NeTEx 2](#netex-2).


* A file that declares a version older than the configured minimum (`antu.validation.minimum-netex-version`,
  1.16 by default) gets the **warning** `OUTDATED_NETEX_VERSION`. The file is still validated against the schema
  of the version it declares and the warning does not make the dataset invalid.
* A file that declares an unknown version is rejected with `UNSUPPORTED_NETEX_VERSION`
  (`CRITICAL`).
* A file whose `version` attribute is missing or does not have the three `:`-separated parts is validated
  against the most recent schema.

## Validation profiles

A validation request names a profile, which decides the rules that run. Marduk chooses the profile; its
README lists [which profile is used at which stage](https://github.com/entur/marduk#validation-stages-and-profiles).

| Profile | Used for | What it checks |
|---|---|---|
| `Timetable` | Timetable datasets of Norwegian codespaces | XML Schema, the Nordic NeTEx Profile rules, ids and references, the Norwegian stop place and organisation registers, timetable consistency (passing times, speeds, distances, interchanges) |
| `TimetableSweden` | Timetable datasets of Swedish codespaces | XML Schema and the profile rules, adapted to Swedish deliveries: stop places are part of the dataset, and the Norwegian organisation register and NSR codespace declaration are not required. The timetable consistency rules do not run |
| `TimetableFinland` | Timetable datasets of Finnish codespaces | As `Timetable`, without the checks against the Norwegian organisation register and NSR codespace declaration, and accepting stop places in the dataset |
| `TimetableFlexibleTransport` | Flexible transport datasets exported from Nplan, Entur's editor for flexible transport | XML Schema, the profile rules, ids and references, file names, flexible areas |
| `ImportTimetableFlexibleTransport` | Flexible transport datasets delivered through the operator portal | As `TimetableFlexibleTransport`, and the dataset may contain only flexible lines |
| `TimetableFlexibleTransportMerging` | The timetable dataset and the flexible transport dataset of a codespace, combined | Only that ids are unique across the two parts. No XML Schema validation: both parts were validated before they were combined |
| `Stop` | Stop place datasets | XML Schema, ids and references |

**The same profile is applied to the dataset a provider delivers and to the filtered or exported dataset that
is published.** The published dataset is validated a second time, on its own, after the pipeline has processed
it.

## Rules and severities

**[docs/rules.md](docs/rules.md) lists every rule of every profile with its severity.** It is generated from
the validator configuration and a test fails when it is out of date, so it is the reference.

Where a severity comes from:

* Every rule has a default name, message and severity in the code. The generic rules are defined in
  [netex-validator-java](https://github.com/entur/netex-validator-java), the rules specific to Entur in this
  repository.
* [`src/main/resources/configuration.antu.yaml`](src/main/resources/configuration.antu.yaml) can override the
  name or severity of a rule for all profiles. It lists only the rules where Antu deviates from the default,
  and is currently empty. A rule that is not in the file keeps its default.
* Two profiles add a second file on top of it:
  [`configuration.antu.flex.yaml`](src/main/resources/configuration.antu.flex.yaml) for the flexible transport
  profiles and [`configuration.antu.sweden.yaml`](src/main/resources/configuration.antu.sweden.yaml) for
  `TimetableSweden`. The same rule can therefore have different severities in different profiles: incomplete
  passing times are an error in `Timetable` and a warning in `TimetableFlexibleTransport`.

In addition to the rules of the validator library, Antu validates against the
[National Stop Register](https://stoppested.entur.org/) (references to stop places and quays must exist) and
against the organisation register (the authority a line refers to must exist in it).

### Dataset-wide rules

These rules need the whole dataset and run after every file has been validated, only when no file has an
error. They are not in `docs/rules.md`.

| Rule code | Description | Severity | Profiles | Feature flag |
|---|---|---|---|---|
| DUPLICATE_LINE_NAME | The same line name is used in several line files | WARNING | `Timetable`, `TimetableFinland` | |
| FROM_POINT_REF_IN_INTERCHANGE_IS_NOT_PART_OF_FROM_JOURNEY_REF | FromPointRef in interchange is not a part of FromJourneyRef | WARNING | `Timetable`, `TimetableFinland` | |
| TO_POINT_REF_IN_INTERCHANGE_IS_NOT_PART_OF_TO_JOURNEY_REF | ToPointRef in interchange is not a part of ToJourneyRef | WARNING | `Timetable`, `TimetableFinland` | |
| RULE_SERVICE_JOURNEYS_HAS_TOO_LONG_WAITING_TIME_WARNING | Interchange waiting time is longer than expected | WARNING | `Timetable` | `interchange-waiting-time-validation-enabled` |
| RULE_NO_INTERCHANGE_POSSIBLE | Feeder and consumer vehicle journeys have no interchange possibilities | WARNING | `Timetable` | `interchange-waiting-time-validation-enabled` |
| INTERCHANGE_ALIGHTING_NOT_ALLOWED_FOR_ALIGHTING_STOP | Alighting is not allowed at the interchange alighting stop | WARNING | `Timetable` | `interchange-alighting-and-boarding-validation-enabled` |
| INTERCHANGE_BOARDING_NOT_ALLOWED_FOR_BOARDING_STOP | Boarding is not allowed at the interchange boarding stop | WARNING | `Timetable` | `interchange-alighting-and-boarding-validation-enabled` |
| RULE_NON_EXISTING_SERVICE_JOURNEY_REF | ServiceJourneyInterchange refers to a non-existing service journey | ERROR | `Timetable` | `interchange-service-journey-references-exist-validator-enabled` |
| RULE_NON_EXISTING_STOP_POINT_REF | ServiceJourneyInterchange refers to a non-existing scheduled stop point | ERROR | `Timetable` | `interchange-service-journey-references-exist-validator-enabled` |


## Validation reports

Each validation produces a report: a JSON document listing every entry (rule, severity, message, file, line)
and the number of entries per rule.

* **Data providers** read the report of their deliveries in the operator portal.
* The portal gets it from Antu's REST API, `GET /services/validation-report/{codespace}/{reportId}`. The API is
  OAuth2-protected and the caller must have the right to edit the timetable data of that codespace. Responses
  are gzipped when the caller sends `Accept-Encoding: gzip`.
* **Data consumers have no access to the reports.** They are not published with the datasets on the Open Data
  Portal. What a consumer can rely on is the definition of "valid" on this page: a published dataset had no
  `ERROR` and no `CRITICAL` entry, and may have warnings.

## NeTEx 2

### Accepting NeTEx 2.0 datasets

Whether a file that declares NeTEx 2.0 is accepted is a setting of each Antu environment:
`antu.validation.latest-supported-netex-major-version`. When it is `1`, a file that declares 2.0 is rejected
with `UNSUPPORTED_NETEX_MAJOR_VERSION` (`CRITICAL`), even though a 2.0 schema is available. When it is `2`, the
file is validated against the NeTEx 2.0 schema.

The value of each environment is `antu.validation.latestSupportedNetexMajorVersion` in
[`helm/antu/env/values-kub-ent-dev.yaml`](helm/antu/env/values-kub-ent-dev.yaml),
[`values-kub-ent-tst.yaml`](helm/antu/env/values-kub-ent-tst.yaml) and
[`values-kub-ent-prd.yaml`](helm/antu/env/values-kub-ent-prd.yaml). Those files are what is deployed, so they
are the place to check what an environment accepts today.

### NeTEx 2 compatibility rules

The rules `NETEX_2_COMPATIBILITY_1` to `NETEX_2_COMPATIBILITY_9` tell a provider that still declares NeTEx 1.x
which constructs in the dataset will be XML Schema errors once it declares NeTEx 2.0:

| Rule code | Construct |
|---|---|
| NETEX_2_COMPATIBILITY_1 | `order` attribute lower than 1 |
| NETEX_2_COMPATIBILITY_2 | The same `id` and `version` on several ordered elements, such as `DayTypeAssignment` or `NoticeAssignment` |
| NETEX_2_COMPATIBILITY_3 | The `publication` attribute, which NeTEx 2.0 does not define |
| NETEX_2_COMPATIBILITY_4 | Reference to a `DataSource` that is not in the same file |
| NETEX_2_COMPATIBILITY_5 | `dataSourceRef` attribute that matches no `DataSource` in the file |
| NETEX_2_COMPATIBILITY_6 | `TrainElement` in `ResourceFrame/vehicles` |
| NETEX_2_COMPATIBILITY_7 | `EuroClass` after `ReversingDirection`, `SelfPropelled` or `TypeOfFuel` in `VehicleType` |
| NETEX_2_COMPATIBILITY_8 | `PassengerCapacity` without `id` or `version` |
| NETEX_2_COMPATIBILITY_9 | Several `OperatingDay` with the same `CalendarDate` and version |

**They are warnings and do not reject a dataset.** A published dataset may contain all of these constructs.
In a file that declares NeTEx 2.0 the same constructs are XML Schema errors, which are `CRITICAL`.

# Data flow

Antu receives NeTEx validation requests from [Marduk](https://github.com/entur/marduk).
The request refers to a given NeTEx codespace and a NeTEx dataset (zip archive) stored in a Google Cloud Storage
bucket.  
Antu extracts the individual PublicationDelivery files from the NeTEx archive and register a validation job for each of
them in a PubSub topic.  
The resulting workload is then split among the running Antu Kubernetes pods, processed asynchronously and in parallel.
Each validation job produces a JSON-serialized ValidationReport object.  
When all validation jobs are complete, the individual ValidationReports are combined in a single object and stored in
GCS under a unique report ID.  
Antu sends a message to a PubSub topic to notify Marduk that the validation is complete.

Antu uses the [NeTEx validator library](https://github.com/entur/netex-validator-java) to execute the validation
rules. Which validators a profile runs is wired in `config/TimetableDataValidatorConfig.java`,
`config/StopPlaceDataValidatorConfig.java`, `config/flex/`, `sweden/config/` and `finland/config/`.

Adding or removing a validator, or changing a severity, changes [docs/rules.md](docs/rules.md). Regenerate it:

```
./mvnw test -P prettierSkip -Dtest=RuleDocumentationTest -Dantu.rules.doc.update=true
```

# Kubernetes integration

Antu is designed so that the validation workload splits evenly across many small pods rather than a few large
ones, which makes Kubernetes scheduling more efficient. Each pod validates one file at a time
(`jobConsumers`), so heap is bounded per pod and throughput comes from adding pods.

A Horizontal Pod Autoscaler adjusts the pod count from the `AntuJobQueue` backlog and from CPU. It scales up
immediately, because a dataset fans out into its line files all at once and the work is already queued, and
down slowly, because stopping a pod mid-validation costs the shutdown drain and possibly a revalidated file.
Both thresholds live in `helm/antu/env/values-kub-ent-*.yaml` under `common.hpa.spec.metrics`, the scaling
behaviour in `helm/antu/values.yaml`, and the HPA acts on whichever of them asks for more pods.

# Parallel processing

The Nordic NeTEx Profile mandates that datasets are delivered as single-line files within a zip archive with,
optionally, a set of "common files" that gather objects shared between lines.  
This means that validation of individual line files can be run in parallel and mostly independently of one another, with
the following exceptions:

* **validating references** from a line file to a shared object in a "common file" requires that common files are
  processed first, and line files afterwards, so that all shared ids can be collected before validating the line files.
* **validating NeTEx ids uniqueness** across the dataset needs to be synchronized.
  Antu uses distributed locks and distributed collections stored in Redis to ensure proper synchronization between
  concurrent jobs.

# Coordination

Every step of a validation ends by putting the next job on `AntuJobQueue`, and any pod may pick it up. Two points in the
pipeline have to wait for the whole dataset:

* line files may not be validated until every common file is,
* the individual reports may not be merged until every file has produced one.

Both are counted in Redis: each file records its arrival in a set, and the caller that both completes the set and wins an
atomic claim on it starts the next step. Recording the same file twice is harmless, which is what makes this safe under
PubSub redelivery.

The work that must not run on more than one pod at a time, the stop place changelog consumer, priming the stop place
cache and deciding when the caches are refreshed, is guarded by a leader election, also a lease in Redis.

# Local environment configuration

Antu builds and runs on **JDK 25**. The Maven enforcer rejects anything older, so `./mvnw` on an older JDK
fails at `validate` with `Detected JDK ... is not in the allowed range [25,)` rather than anything more
helpful.

A minimal local setup requires a Redis memory store, a Google PubSub emulator and access to the stop place
registry ([Tiamat](https://github.com/entur/tiamat)) and the organization registry.

The whole pipeline can also be run locally with docker-compose or a local Kubernetes cluster from the
[marduk-pipeline](https://github.com/entur/marduk-pipeline) repository, which is usually less work than wiring
the dependencies up by hand.

## Redis memory store

Antu uses a memory store to store the cache of stop places and organizations, as well as temporary files created during
the validation process.  
A Docker Redis memory store instance can be used for local testing:

```
docker run -p 6379:6379 --name redis-antu redis:7-alpine
```

## Google PubSub emulator

See https://cloud.google.com/pubsub/docs/emulator for details on how to install the Google PubSub emulator.  
The emulator is started with the following command:

```
gcloud beta emulators pubsub start
```

and will listen by default on port 8085.

The emulator port must be set in the Spring Boot application.properties file as well:

```
spring.cloud.gcp.pubsub.emulator-host=localhost:8085
```

### Additional instructions for Mac OS when validating large datasets

When validating large datasets, Google PubSub emulator may start to fail processing messages due to Mac OS limitations
on the number of ephemeral ports available for outgoing connections.

This limit can be configured by setting the following values in `/etc/sysctl.conf` (if file does not exist, create it):

```
net.inet.ip.portrange.first=32768
net.inet.ip.portrange.last=65535
```

Mac will need to be restarted for changes to take effect.

## Access to the stop place registry

The stop place cache is built from the NeTEx export Tiamat writes to the marduk bucket, and kept current
by the stop place changelog. Both are configured in the Spring Boot application.properties file:

```
antu.netex.stop.current.filename=tiamat/CurrentAndFuture_latest.zip
antu.stop.refresh.cron=0 */15 * * * *
org.rutebanken.helper.stopplace.changelog.repository.url=http://tiamat.<env>.entur.internal/services/stop_places
```

## Access to the organization registry

Authorities are checked against the agreement registry, configured in the Spring Boot application.properties
file:

```
antu.agreement.registry.url=https://agreement-registry
```

## Spring boot configuration file

The application.properties file used in unit tests src/test/resources/application.properties can be used as a
template.  
The Kubernetes configmap helm/antu/templates/configmap.yaml can also be used as a template.

## Starting the application locally

- Run `./mvnw package` to generate the Spring Boot jar. Requires JDK 25.
- The application can be started with the following command line:  
  ```java -Xmx500m -Dspring.config.location=/path/to/application.properties -Dfile.encoding=UTF-8 -jar target/antu-*.jar```
