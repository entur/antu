FROM gcr.io/distroless/java25-debian13:nonroot@sha256:1824306a43ade0e23658a606e8b6bd4422778a5e5d437cfc7c4035dce32396ca AS builder
WORKDIR /builder
COPY target/*-SNAPSHOT.jar application.jar
RUN [ "java", "-Djarmode=tools", "-jar", "application.jar", "extract", "--layers", "--destination", "extracted" ]

FROM gcr.io/distroless/java25-debian13:nonroot@sha256:1824306a43ade0e23658a606e8b6bd4422778a5e5d437cfc7c4035dce32396ca
WORKDIR /deployments
COPY --from=builder /builder/extracted/dependencies/ ./
COPY --from=builder /builder/extracted/spring-boot-loader/ ./
COPY --from=builder /builder/extracted/snapshot-dependencies/ ./
COPY --from=builder /builder/extracted/application/ ./
# Flags that the code needs. The memory and GC flags are JDK_JAVA_OPTIONS in helm/antu/values.yaml.
# sun-misc-unsafe-memory-access: load-bearing on JDK 24 and later. Kryo's FieldSerializer calls
# Unsafe.objectFieldOffset, and Kryo is the codec for every Redis structure the pipeline runs on: the
# validation state, the barrier arrival sets, the temporary files. JDK 25 still defaults to warn, so
# without this the pods work until a base image bump flips the default to deny, and then no pod can
# read or write Redis at all. Verified on 25.0.4: records survive deny, plain POJOs do not.
ENTRYPOINT [ "java", "--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow", "--add-opens=java.base/java.nio=ALL-UNNAMED", "--add-opens=java.base/sun.nio.ch=ALL-UNNAMED", "-jar", "application.jar" ]
