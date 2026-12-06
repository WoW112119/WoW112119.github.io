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
