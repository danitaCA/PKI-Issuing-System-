# Package and test first. No repository, runtime credentials or token data in the build context.
FROM nginx@sha256:785835ea65db4bba6f021acc0f3be91b0fef76a53fe41f8588c6698d2aed0606 AS edge
RUN --mount=type=bind,source=backend/target/updates-proxy,target=/updates,ro apk add --no-network /updates/*.apk
COPY deploy/nginx.conf /etc/nginx/nginx.conf
COPY frontend/dist/ /srv/ui/
USER 101:101
ENTRYPOINT ["nginx","-g","daemon off;"]

FROM eclipse-temurin@sha256:82cf3d9ccbe1ed46252008d51b2f2329e6b9e8a2f4394c4bebefc3ea7f4b1372 AS runtime
RUN --mount=type=bind,source=backend/target/updates-app,target=/updates,ro apk add --no-network /updates/*.apk
COPY backend/target/pki-issuing-ca-1.0.0-SNAPSHOT.jar /srv/ca.jar
ENV JAVA_TOOL_OPTIONS="-Xmx384m -XX:ActiveProcessorCount=2 -XX:+UseSerialGC"
USER 10001:10001
ENTRYPOINT ["java","-jar","/srv/ca.jar"]

FROM runtime AS lab
USER 0
# Verify APK signatures against the base image's trust store offline.
RUN --mount=type=bind,source=backend/target/apks,target=/packages,ro \
    apk add --no-network /packages/*.apk && softhsm2-util --version
COPY deploy/lab.sh /srv/lab.sh
USER 10001:10001
ENTRYPOINT ["/bin/sh","/srv/lab.sh"]
