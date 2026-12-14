FROM eclipse-temurin:17-jdk AS build
WORKDIR /app
COPY src ./src
COPY lib/h2.jar ./lib/h2.jar
RUN mkdir -p out data && javac --release 17 --add-modules jdk.httpserver -cp 'lib/*' -d out $(find src -name '*.java')

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/out ./out
COPY --from=build /app/lib ./lib
COPY frontend ./frontend
RUN mkdir -p /app/data
EXPOSE 8080
CMD ["sh", "-c", "exec java --add-modules jdk.httpserver -Dnutri.port=${PORT:-8080} -cp 'out:lib/*' main.Main"]
