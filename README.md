# Jeff Wonder — Computer Science ePortfolio

## Code Review Link

**[Code Review](https://drive.google.com/file/d/1fMyhOt7PUk31n6FytOn2q3ZlO7uYibrr/view?usp=sharing)**

---

## Software Design and Engineering

* **[Original Artifact](https://github.com/WoW112119/WoW112119.github.io/tree/main/Module-5/original)**
* **[Enhanced Artifact](https://github.com/WoW112119/WoW112119.github.io/tree/main/Module-5/enhanced)**

### Artifact Description
This artifact is a Contact Management System originally created in CS-320 as a standalone, in-memory Java application focused on defensive programming, input validation, and JUnit testing.

### Justification and Enhancements
I selected this artifact to showcase my backend software engineering skills by refactoring a monolithic, non-scalable app into a layered Spring Boot REST API with separate Controller, Service, and Model layers. I improved the artifact by adding centralized `@RestControllerAdvice` exception handling for proper HTTP 400/409 responses and a GitHub Actions CI pipeline to automate testing on every commit.

### Reflection and Course Outcomes
Refactoring this project reinforced Spring MVC separation of concerns and taught me how to manage legacy technical debt—specifically configuring Maven runtimes and converting intentional validation flaws into characterization tests so the CI pipeline flags known defects cleanly. This enhancement meets the software design and engineering course outcomes by turning a basic Java app into a production-ready web service, while the algorithmic and database outcomes remain scheduled for upcoming enhancements.

---

## Algorithms and Data Structures

* **[Original Artifact](https://github.com/WoW112119/WoW112119.github.io/tree/main/Module-5/original)**
* **[Enhanced Artifact](https://github.com/WoW112119/WoW112119.github.io/tree/main/Module-6/enhanced)**

### Artifact Description
This artifact expands the CS-320 Contact and Task Management System—previously refactored into a Spring Boot REST API—by adding an algorithmic task scheduling engine exposed through dedicated REST endpoints.

### Justification and Enhancements
I selected this artifact to demonstrate how data structure design drives backend scalability, replacing an O(n) linear scan with a thread-safe binary min-heap (`PriorityQueue`), a `HashMap` for O(1) lookups and lazy deletion, and a time-invariant dynamic priority key with aging to prevent starvation. Benchmarking 10,000 random tasks showed a 209x reduction in comparisons (239,310 vs. 49,995,000) and a ~22x local speedup, backed by 127 passing unit and MockMvc tests.

### Reflection and Course Outcomes
Factoring the current time out of the per-task heap key to preserve O(log n) ordering—while making `Task` immutable and moving queue actions to `/api/tasks/queue/next` (GET) and `/api/tasks/queue/claim` (POST)—reinforced how data structure invariants and API design must work together. This enhancement meets the algorithmic design, trade-off evaluation, and security mindset outcomes (using a server-side `Clock` bean to prevent client timestamp spoofing), with database persistence scheduled for the final enhancement.

---

## Databases

* **[Original Artifact](https://github.com/WoW112119/WoW112119.github.io/tree/main/Module-5/original)**
* **[Enhanced Artifact](https://github.com/WoW112119/WoW112119.github.io/tree/main/Module-7/enhanced)**

### Artifact Description
This artifact completes the evolution of the CS-320 Contact and Task Management System—previously refactored into a Spring Boot REST API with a MinHeap task scheduler—by replacing in-memory storage with a persistent, normalized PostgreSQL database.

### Justification and Enhancements
I selected this artifact to demonstrate relational data modeling, transactional integrity, and database security using Flyway migrations (`V1__init.sql`), Hibernate validate-only mode, a normalized `contacts`/`tasks` schema with `ON DELETE RESTRICT` and an indexed foreign key, and separate JPA entities implementing `Persistable<String>` to prevent silent overwrites on duplicate IDs. Security and reliability are enforced through parameterized JPQL queries, environment-only credentials, sanitized 409 error responses, pessimistic row locking (`SELECT ... FOR UPDATE`), and an expanded suite of 155 tests (137 unit/controller tests and 18 PostgreSQL 17 Testcontainers integration and SQL injection tests).

### Reflection and Course Outcomes
Keeping the in-memory MinHeap synchronized with PostgreSQL taught me to run `TransactionTemplate` inside the `synchronized` lock, reload the heap via `SmartInitializingSingleton` before Tomcat accepts traffic, and truncate Java nanosecond timestamps to PostgreSQL microseconds for deterministic restart tie-breaking. This enhancement completes the remaining database engineering and security mindset outcomes from Module One, finalizing all three technical enhancement categories for the ePortfolio.
