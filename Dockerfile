# ==========================================
# Giai đoạn 1: Build file JAR
# ==========================================
FROM maven:3.9.6-eclipse-temurin-21-alpine AS builder

# Thiết lập thư mục làm việc trong container
WORKDIR /app

# Copy file cấu hình maven
COPY pom.xml .

# Tải trước các dependencies để cache (giúp build nhanh hơn ở lần sau)
RUN mvn dependency:go-offline -B

# Copy toàn bộ source code vào container
COPY src ./src

# Build ra file JAR (bỏ qua chạy Test để deploy nhanh hơn)
RUN mvn clean package -DskipTests

# ==========================================
# Giai đoạn 2: Chạy ứng dụng (Runtime)
# ==========================================
# Dùng bản JRE nhẹ nhàng để chạy app, giảm dung lượng image
FROM eclipse-temurin:21-jre-alpine

WORKDIR /app

# Copy file JAR đã build từ Giai đoạn 1 sang
COPY --from=builder /app/target/*.jar app.jar

# Expose port mà Spring Boot sẽ chạy
EXPOSE 8080

# Lệnh khởi chạy ứng dụng
ENTRYPOINT ["java", "-jar", "app.jar"]
