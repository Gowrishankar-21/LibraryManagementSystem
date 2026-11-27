# ---- Stage 1: compile ----
FROM eclipse-temurin:17-jdk AS build
WORKDIR /app
COPY library/ library/
RUN javac -d out library/*.java

# ---- Stage 2: run ----
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/out out
# Render injects PORT at runtime; 8080 is the local default.
ENV PORT=8080
EXPOSE 8080
CMD ["java", "-cp", "out", "library.WebApp"]
