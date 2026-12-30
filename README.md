# Campus Facility Management System - Backend

Backend of the Campus Facility Management System, a Software Engineering capstone project at FPT University built by a five-member team (May - September 2026). It provides a REST API for hall booking, equipment borrowing, inventory, warranty and user management.

> The project is complete and the hosted version has been taken down. Follow [Local Development Setup](#local-development-setup) to run it yourself.

## My Role

**Mai Tien Trung - Team Leader & Backend Developer**

- Built the Excel equipment import, with a preview step that reports the result of each row before anything is saved.
- Built inventory audits, SKU tracking and warranty management, using pessimistic locks to keep concurrent stock updates consistent.
- Built JWT authentication with refresh-token rotation, password recovery and role-based access control.
- Assigned tasks, tracked progress and aligned the work with our mentor.

## Core Features

### 1. Automated Hall Booking
- **Self-Service Booking:** Lecturers can automatically book campus halls/rooms in real-time.
- **Instant Notifications:** Automated email confirmations are dispatched to lecturers immediately upon successful reservation.

### 2. Equipment Borrowing & Inventory Management
- **Borrow & Return Workflow:** Lecturers can submit requests to borrow or return warehouse equipment.
- **Condition Tracking:** The system captures the condition of equipment upon return (e.g., intact, damaged) to facilitate maintenance or replacement.
- **Equipment Catalog:** Comprehensive management of physical assets, categories, brands, and individual SKUs with soft-delete mechanisms.
- **Excel Import:** Equipment can be imported from Excel, with validation, duplicate matching and a preview before saving.
- **Inventory Audits & Warranty:** Audit sessions compare actual stock with system records; warranty information is tracked per item.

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
- **Images:** Equipment images and user avatars are stored on Cloudinary.
- **Warranty Documents:** Warranty files are stored on Supabase Storage.

### 6. AI Insights
- **Gemini API:** Generates short insights from aggregated warehouse and warranty statistics.

## Tech Stack

- **Language:** Java 21
- **Framework:** Spring Boot 4.0.3
- **Database:** PostgreSQL (Neon)
- **Database Migration:** Flyway
- **Security:** Spring Security & JWT (JJWT 0.12.3)
- **Object Mapping:** MapStruct
- **API Documentation:** Swagger UI (springdoc-openapi 3.0.2)
- **Excel Processing:** Apache POI 5.2.5
- **File Storage:** Cloudinary, Supabase Storage
- **Email:** SendGrid
- **AI:** Google Gemini API
- **Testing:** JUnit, JaCoCo
- **Deployment:** Docker
- **ORM:** Spring Data JPA / Hibernate

## Project Structure

```text
src/main/java/com/capstone/campus_facility_management/
├── common/         # Shared constants, utilities, and API wrappers (e.g., ApiResponse)
├── config/         # Configuration classes (Security, Swagger, CORS, JwtAuthFilter)
├── controller/     # REST API Controllers (endpoints prefixed with /api/v1/)
├── dev/            # Development-only tools (database reset, separate profile)
├── dto/            # Data Transfer Objects for API requests and responses
├── entity/         # JPA Entities representing database tables
├── exception/      # Global exception handling and custom exceptions
├── mapper/         # MapStruct mappers between entities and DTOs
├── repository/     # Data access layer (Spring Data JPA interfaces)
├── scheduler/      # Scheduled jobs (reminders, no-show, overdue, auto-approval)
├── security/       # Custom permission checks
├── service/        # Business logic interfaces
│   └── implement/  # Concrete implementations of the service interfaces
└── utils/          # Helper functions and utilities
```

## Coding Conventions

The team followed these rules:

1. **Service Pattern:** 
   - Define business logic contracts as `Interfaces` in the `service/` package.
   - Place concrete implementations in the `service/implement/` sub-package.
2. **Dependency Injection:** Use the `@RequiredArgsConstructor` annotation (Lombok) with `final` fields for constructor injection instead of `@Autowired`.
3. **Response Wrapper:** All API endpoints must return data wrapped in the standard `ApiResponse<T>` object.
4. **Asynchronous Processing:** Email sending operations must be annotated with `@Async` to prevent blocking the main thread.
5. **API Prefix:** All API endpoints must begin with the `/api/v1/` prefix.

## Local Development Setup

### 1. Prerequisites
- Java 21 (JDK 21)
- Maven
- PostgreSQL (Local instance or cloud service like Neon)

### 2. Application Configuration

`application.properties` reads its settings from environment variables. For local development, create a `.env` file in the project root (see `.env.example`):

```properties
DATABASE_URL=jdbc:postgresql://localhost:5432/campus_facility_management
DATABASE_USERNAME=postgres
DATABASE_PASSWORD=your_password
JWT_SECRET=your_long_random_secret
CLOUDINARY_CLOUD_NAME=your_cloud_name
CLOUDINARY_API_KEY=your_api_key
CLOUDINARY_API_SECRET=your_api_secret
SENDGRID_API_KEY=your_api_key
GEMINI_API_KEY=your_api_key
SUPABASE_URL=https://your-project.supabase.co
SUPABASE_SERVICE_KEY=your_service_key
```

Never commit real keys, in `.env` or in `application.properties`.

### 3. Running the Application

You can run the application directly from your IDE or use the Maven wrapper from the command line:

```bash
./mvnw spring-boot:run
```

Or build the JAR and run it:

```bash
./mvnw clean package -DskipTests
java -jar target/campus-facility-management-0.0.1-SNAPSHOT.jar
```

Or use Docker:

```bash
docker build -t campus-facility-management .
docker run --env-file .env -p 8080:8080 campus-facility-management
```

When running in Docker, `localhost` in `DATABASE_URL` points to the container itself. Use `host.docker.internal` to reach a database on your machine (Docker Desktop).

### 4. Running the Tests

```bash
./mvnw test
```

Some integration tests start the full application, so the environment variables above and a running database are required. Use a separate test database.

## API Documentation (Swagger UI)

Once the application is running, you can explore and test the available endpoints using the auto-generated OpenAPI documentation:

- **Swagger UI URL:** `http://localhost:8080/swagger-ui.html`
- *(Note: Port 8080 is default unless overridden in `application.properties`)*

## Database Migration Notes (Flyway)

Migrations in `src/main/resources/db/migration` run automatically when the application starts (see `FlywayConfig`). Start with an empty database and change the seeded admin password before deploying.

## Acknowledgements

Thank you to my teammates for building this project together, and to our mentor for the guidance throughout the capstone.
