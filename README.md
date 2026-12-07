# Jeff Wonder — Computer Science ePortfolio

## Professional Self-Assessment

I earned my Bachelor’s in Computer Science and built this ePortfolio as a springboard for moving from commercial CDL trucking into software engineering. The program gave me the opportunity to take my hands-on, problem-solving experience and turn it into actual engineering skills, which has led directly to my current Quality Assurance Engineering Co-op and my subsequent move into a backend development role next semester. The program has instilled in me engineering values around writing clean, reusable code and treating software security as a core value.

### Collaborating in a Team Environment

My QA Engineering co-op has been absolutely vital in terms of learning how to work as part of a software development team. I've built a Postman collection for API testing and used a Selenium framework for automated UI testing. It's given me a real insight into the way the team works, the importance of adhering to team coding standards, the value of incorporating feedback from code reviews, and the importance of writing maintainable test suites that will catch regressions as early as possible.

### Communicating with Stakeholders

Building a fitness coaching mobile app for a friend has been my first real-world experience communicating with a non-technical stakeholder. It taught me how to explain technical decisions like database structure, UI flows, and platform choice in a way that makes sense to a non-technical entity, and how to get the engineering trade-offs right in the context of the user.

### Data Structures and Algorithms

The Data Structures and Algorithms course taught me to be very systematic about the performance trade-offs you make when you're writing code. Implementing the fundamental structures in C++ gave me a solid grounding in how the choice of structure can have a massive impact on both runtime and memory consumption. I take that same approach with my own work when I'm designing a backend service or performing a data lookup.

### Software Engineering and Databases

Designing the coach and client fitness app is really cementing my software engineering and database design skills. We started with a Product Requirements Document and then modeled a fully normalized relational database schema for the key components of the app. This process itself is a real test of my ability to think through entity relationships, data integrity, and the system's long-term maintainability. I’ve had to think about security from the start, assuming inputs will be malformed or adversarial in some way, and design defenses at every level. In practice, that translates to strict input validation at the API level, the use of parameterized queries to prevent SQL injection, keeping credentials out of the source code via environment variables, and never exposing internal stack traces or database schema in any error response. Catching those edge cases in automated tests prior to the code ever reaching production is fundamental to the way I build and test software.

### Portfolio Summary

The artifacts below are a record of the evolution of a CS-320 Java Contact Management System into a production quality backend service via three key enhancements. The first of these is the Software Design and Engineering enhancement which restructures the app as a layered Spring Boot REST API with centralized exception handling and CI via GitHub Actions. The second is the Algorithms and Data Structures enhancement, which introduces an immutable Task model and a thread-safe min-heap priority queue with dynamic aging and lazy deletion, backed up by a deterministic comparison benchmark. The third is the Databases enhancement, which replaces the in-memory storage with a normalized PostgreSQL database with Flyway migrations, pessimistic row locking, and containerized integration tests. All of these enhancements, along with the code review video and the associated narratives, are evidence of my readiness for backend software engineering.

---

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
Refactoring this project reinforced Spring MVC separation of concerns and taught me how to manage legacy technical debt—specifically configuring Maven runtimes and converting intentional validation flaws into characterization tests so the CI pipeline flags known defects cleanly. This enhancement meets the software design and engineering course outcomes by turning a basic Java app into a production-ready web service, laying the foundation for the algorithmic and database enhancements that follow.

---

## Algorithms and Data Structures

* **[Original Artifact](https://github.com/WoW112119/WoW112119.github.io/tree/main/Module-5/original)**
* **[Enhanced Artifact](https://github.com/WoW112119/WoW112119.github.io/tree/main/Module-6/enhanced)**

### Artifact Description
This artifact expands the CS-320 Contact and Task Management System—previously refactored into a Spring Boot REST API—by adding an algorithmic task scheduling engine exposed through dedicated REST endpoints.

### Justification and Enhancements
I selected this artifact to demonstrate how data structure design drives backend scalability, replacing an O(n) linear scan with a thread-safe binary min-heap (`PriorityQueue`), a `HashMap` for O(1) lookups and lazy deletion, and a time-invariant dynamic priority key with aging to prevent starvation. Benchmarking 10,000 random tasks showed a 209x reduction in comparisons (239,310 vs. 49,995,000) and a ~22x local speedup, backed by 127 passing unit and MockMvc tests.

### Reflection and Course Outcomes
Factoring the current time out of the per-task heap key to preserve O(log n) ordering—while making `Task` immutable and moving queue actions to `/api/tasks/queue/next` (GET) and `/api/tasks/queue/claim` (POST)—reinforced how data structure invariants and API design must work together. This enhancement meets the algorithmic design, trade-off evaluation, and security mindset outcomes (using a server-side `Clock` bean to prevent client timestamp spoofing), setting the stage for the database persistence enhancement that follows.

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
