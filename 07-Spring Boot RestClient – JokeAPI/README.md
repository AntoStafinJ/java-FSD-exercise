# 07-Spring Boot RestClient – JokeAPI

A Spring Boot application that calls the external [JokeAPI](https://v2.jokeapi.dev/joke/Programming) Programming endpoint using Spring's `RestClient`, maps the JSON response into a Java `record` DTO, and exposes it through a local REST endpoint.

## Tech Stack

- **Java**: 17
- **Spring Boot**: 3.5.5
- **Build Tool**: Maven
- **Dependencies**: Spring Web (`RestClient`), Spring Boot Test

## Project Structure

```text
src/main/java/com/example/jokes/
├── JokeApiApplication.java
├── config/
│   └── RestClientConfig.java
├── controller/
│   ├── JokeController.java
│   └── GlobalExceptionHandler.java
├── dto/
│   └── JokeResponse.java
└── service/
    └── JokeService.java
```

## Request Flow

```text
Browser / Postman -> JokeController -> JokeService -> RestClient -> JokeAPI
External JSON     -> JokeResponse DTO -> Browser
```

## Endpoint

- **Local API**: `GET http://localhost:8080/api/jokes/programming`
- **External API**: `https://v2.jokeapi.dev/joke/Programming`

### Example Responses

**Single joke**
```json
{
  "error": false,
  "category": "Programming",
  "type": "single",
  "joke": "...",
  "setup": null,
  "delivery": null,
  "id": 12,
  "lang": "en"
}
```

**Two-part joke**
```json
{
  "error": false,
  "category": "Programming",
  "type": "twopart",
  "joke": null,
  "setup": "Question...",
  "delivery": "Answer...",
  "id": 58,
  "lang": "en"
}
```

## Error Handling

`GlobalExceptionHandler` handles upstream communication failures:
- `RestClientResponseException` / `RestClientException` → `502 Bad Gateway`
- Unexpected `Exception` → `500 Internal Server Error`

## Run & Test

Start the application:

```bash
mvn spring-boot:run
```

Run tests:

```bash
mvn test
```

> **Note**: JokeAPI has a rate limit of 120 requests per minute and does not require an API key.
