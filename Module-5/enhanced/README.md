# Software-Testing-and-Automation

[![Java CI](https://github.com/WoW112119/Software-Testing-and-Automation/actions/workflows/maven.yml/badge.svg)](https://github.com/WoW112119/Software-Testing-and-Automation/actions/workflows/maven.yml)

A Spring Boot REST API for managing contacts, enhanced from the original Contact Service project.

## Running the API

Requires Java 17+ and Maven.

```bash
mvn spring-boot:run   # starts on http://localhost:8080
mvn test              # runs the full test suite
```

## Endpoints

| Method | Path | Success | Errors |
|---|---|---|---|
| `POST` | `/api/contacts` | `201 Created` with a `Location` header | `400` invalid field, `409` ID already exists |
| `GET` | `/api/contacts/{id}` | `200 OK` | `404` not found |
| `PUT` | `/api/contacts/{id}` | `200 OK` with the updated contact | `400` invalid field, `404` not found |
| `DELETE` | `/api/contacts/{id}` | `204 No Content` | `404` not found |

`PUT` is a partial update: fields left out of the body keep their current values. Updates are all-or-nothing: if any field is invalid, the request is rejected with `400` and the contact is left unchanged.

Example request body for `POST`:

```json
{"contactId": "1", "firstName": "Jane", "lastName": "Smith", "phone": "9876543210", "address": "456 Oak Ave"}
```

Error responses use the standard [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) problem-details format, for example:

```json
{"status": 400, "title": "Bad Request", "detail": "Invalid phone number. Must be exactly 10 digits.", "instance": "/api/contacts"}
```

Unexpected server errors return a generic `500` message; details are logged on the server and never sent to the client.

## Continuous Integration

A GitHub Actions workflow ([`.github/workflows/maven.yml`](.github/workflows/maven.yml)) runs the full test suite on Java 17 for every push and pull request to `main`. Each run:

- uploads the JUnit reports (`surefire-reports`) as a downloadable artifact, and
- lists every known defect (below) as a warning on the run page and in the run summary, without failing the build.

## Known Defects

These defects were found by the unit tests in `ContactTest`. The original tests used `assertThrows` and failed, exposing them. They have been kept as **characterization tests**: each defective case now uses `assertDoesNotThrow` to pin the current behavior, so **a passing test means the defect is still present**. The affected tests are labelled `KNOWN DEFECT` (via `@DisplayName`) and commented in the code.

| Defect | Input accepted | Test | API impact |
|---|---|---|---|
| Empty contact ID accepted | `contactId = ""` | `testContactIdValidation` | `POST /api/contacts` with `"contactId": ""` returns `201` |
| Empty first name accepted | `firstName = ""` | `testFirstNameValidation`, `testSettersValidation` | `POST` and `PUT` accept `"firstName": ""` |
| Empty address accepted | `address = ""` | `testAddressValidation`, `testSettersValidation` | `POST` and `PUT` accept `"address": ""` |

**Root cause:** in `Contact.java`, only `setLastName` rejects empty strings (`lastName.trim().isEmpty()`). The constructor's ID check, `setFirstName`, and `setAddress` check only for `null` and maximum length.

**When a defect is fixed:** its `assertDoesNotThrow` will fail with a message such as *"Defect fixed? Empty first name is now rejected: restore assertThrows"*. Change that assertion back to `assertThrows`, remove the `KNOWN DEFECT` label from the test, and remove the row from this table. The CI warning disappears automatically once the label is gone.

## Contact Service Project and Reflection reports

Ensuring that code, programs, or software are both functional and secure requires a proactive, multi-layered approach to quality assurance. Functionality is guaranteed by implementing comprehensive testing suites—such as unit tests, integration tests, and regression testing—to verify that every component satisfies its explicit requirements. By maintaining high code coverage and testing boundary conditions (e.g., maximum character limits, null values, and incorrect data types), we can prevent runtime errors before code reaches production. 

Security goes hand-in-hand with functionality and begins with strict input validation. Ensuring that software gracefully rejects malformed or malicious data prevents common vulnerabilities like injection attacks. Additionally, leveraging automation tools for static application security testing and regularly auditing dependencies allows developers to catch security flaws early in the development lifecycle, ensuring the software is both dependable and resilient against external threats.

Interpreting user needs and successfully incorporating them into a program relies on breaking down high-level, ambiguous requirements into concrete, actionable technical constraints. User stories and business requirements must be carefully analyzed to identify core constraints—such as specific string lengths, mandatory fields, or unique identifier rules. 

By adopting methodologies like Test-Driven Development or building tests directly derived from requirement matrices, the code is inherently structured to serve the user's intent. Writing explicit assertions based on these requirements ensures that the software behaves exactly as the client expects, bridging the gap between user expectations and programmatic execution.

My approach to designing software is anchored in scalability, maintainability, and defensive programming. Before writing a single line of production code, it is vital to map out the architecture, data structures, and defensive validation rules required by the system. Designing with modularity in mind—ensuring components have a single, well-defined responsibility—makes the codebase easier to test, maintain, and extend. 

Furthermore, I prioritize designing for testability from the outset. By considering how a feature will be automatically verified during the initial design phase, the resulting code is naturally cleaner, more decoupled, and built to withstand evolving requirements over time.
