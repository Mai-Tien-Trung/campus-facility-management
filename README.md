# Campus Facility Management System - Backend

The Backend project for the Campus Facility Management System - FPT Education. This system provides a robust RESTful API to manage campus assets, equipment inventory, users, and handles internal authentication and authorization.

##  Core Features

### 1. Automated Hall Booking
- **Self-Service Booking:** Lecturers can automatically book campus halls/rooms in real-time.
- **Instant Notifications:** Automated email confirmations are dispatched to lecturers immediately upon successful reservation.

### 2. Equipment Borrowing & Inventory Management
- **Borrow & Return Workflow:** Lecturers can submit requests to borrow or return warehouse equipment.
- **Condition Tracking:** The system captures the condition of equipment upon return (e.g., intact, damaged) to facilitate maintenance or replacement.
- **Equipment Catalog:** Comprehensive management of physical assets, categories, brands, and individual SKUs with soft-delete mechanisms.

### 3. Dynamic Email Notification System
- **Template Engine:** Backend-driven dynamic email templates with customizable placeholder keywords.
- **Dual Notification Flow:** 
  - *Lecturers* receive instant confirmation receipts for their booking and borrowing actions.
  - *Admins* receive structured alerts for equipment borrowing/returning with context-rich data populated dynamically into the templates.

### 4. User & Access Management (Admin & Lecturer)
- **Role-Based Access:** Strict authorization distinguishing between System Admins and Lecturers using Spring Security & JWT.
- **Lecturer Onboarding:** Admins can efficiently bulk-import lecturer accounts via Excel files (Apache POI).
- **Account Security:** Full authentication flow including Refresh Tokens and secure "Forgot Password" recovery.

### 5. Media & Storage Integration
- **Cloud Storage:** Seamless upload and management of equipment images and user avatars via Cloudinary.

##  Tech Stack

- **Language:** Java 21
- **Framework:** Spring Boot 4.0.3
- **Database:** PostgreSQL (Neon)
- **Database Migration:** Flyway
- **Security:** Spring Security & JWT (JJWT 0.12.3)
- **Object Mapping:** MapStruct
- **API Documentation:** Swagger / OpenAPI 3.0.2
- **Excel Processing:** Apache POI 5.2.5
- **Media Storage:** Cloudinary
- **ORM:** Spring Data JPA / Hibernate

## 📂 Project Structure

```text
src/main/java/com/capstone/campus_facility_management/
├── common/         # Shared constants, utilities, and API wrappers (e.g., ApiResponse)
├── config/         # Configuration classes (Security, Swagger, CORS, JwtAuthFilter)
├── controller/     # REST API Controllers (endpoints prefixed with /api/v1/)
├── dto/            # Data Transfer Objects for API requests and responses
├── entity/         # JPA Entities representing database tables
├── exception/      # Global exception handling and custom exceptions
├── repository/     # Data access layer (Spring Data JPA interfaces)
├── service/        # Business logic interfaces
│   └── implement/  # Concrete implementations of the service interfaces
└── utils/          # Helper functions and utilities
```

##  Coding Conventions

The development team must adhere to the following rules:

1. **Service Pattern:** 
   - Define business logic contracts as `Interfaces` in the `service/` package.
   - Place concrete implementations in the `service/implement/` sub-package.
2. **Dependency Injection:** Use the `@RequiredArgsConstructor` annotation (Lombok) with `final` fields for constructor injection instead of `@Autowired`.
3. **Response Wrapper:** All API endpoints must return data wrapped in the standard `ApiResponse<T>` object.
4. **Asynchronous Processing:** Email sending operations must be annotated with `@Async` to prevent blocking the main thread.
5. **API Prefix:** All API endpoints must begin with the `/api/v1/` prefix.

##  Local Development Setup

### 1. Prerequisites
- Java 21 (JDK 21)
- Maven
- PostgreSQL (Local instance or cloud service like Neon)

### 2. Application Configuration
Update the `src/main/resources/application.properties` file with your local environment values:

```properties
# Database Configuration
spring.datasource.url=jdbc:postgresql://localhost:5432/campus_facility_management
spring.datasource.username=postgres
spring.datasource.password=123456

# JWT Configuration
app.jwt.secret=CHANGE_ME_TO_A_256BIT_SECRET_KEY_FOR_PRODUCTION

# Email Configuration (for testing email features)
spring.mail.username=your_gmail@gmail.com
spring.mail.password=your_app_password

# Cloudinary Configuration (for Image Uploads)
cloudinary.cloud-name=${CLOUDINARY_CLOUD_NAME}
cloudinary.api-key=${CLOUDINARY_API_KEY}
cloudinary.api-secret=${CLOUDINARY_API_SECRET}
```
*(Tip: Consider using Environment Variables instead of hardcoding sensitive keys in the properties file).*

### 3. Running the Application

You can run the application directly from your IDE or use the Maven wrapper from the command line:

```bash
./mvnw spring-boot:run
```

Or build the JAR and run it:

```bash
./mvnw clean install
java -jar target/campus-facility-management-0.0.1-SNAPSHOT.jar
```

##  API Documentation (Swagger UI)

Once the application is running, you can explore and test the available endpoints using the auto-generated OpenAPI documentation:

- **Swagger UI URL:** `http://localhost:8080/swagger-ui.html`
- *(Note: Port 8080 is default unless overridden in `application.properties`)*

##  Database Migration Notes (Flyway)
In the local development environment, Flyway might be disabled by default (`spring.flyway.enabled=false`). To apply database scripts located in `src/main/resources/db/migration`, ensure you set `spring.flyway.enabled=true`.