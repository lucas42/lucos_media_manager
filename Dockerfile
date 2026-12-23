FROM maven:3.10.3-eclipse-temurin-27-alpine AS build

COPY pom.xml ./
COPY src ./src
RUN mvn clean package -Dmaven.test.skip=true



FROM alpine:3.25.1
ARG VERSION
ENV VERSION=$VERSION
WORKDIR /web/lucos/lucos_media_manager

RUN apk add openjdk25
COPY --from=build target/manager-latest.jar manager.jar

CMD [ "java", "-Xlog:gc*,safepoint:stdout:time,level,tags", "-cp", "manager.jar", "Manager"]