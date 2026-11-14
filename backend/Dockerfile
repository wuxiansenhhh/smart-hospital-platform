# ---- 构建阶段 ----
FROM maven:3.6-jdk-8 AS build
WORKDIR /app
# 先拷贝 pom 利用缓存拉取依赖
COPY pom.xml .
RUN mvn -B -q dependency:go-offline || true
COPY src ./src
RUN mvn -B -q clean package -DskipTests

# ---- 运行阶段 ----
FROM eclipse-temurin:8-jre
WORKDIR /app
COPY --from=build /app/target/hospital-backend.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
