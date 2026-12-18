# YouTube Clone (Spring Boot + Oracle Database)

A full-stack YouTube clone built with **Spring Boot 3**, **Oracle Database (`ojdbc11`)**, **Spring Security + JWT**, and a built-in responsive **Dark/Light YouTube Web UI**.

## Features
- **Video Feed & Discovery**: Home feed, Trending (popular), category filter pills, and real-time search.
- **Video Streaming & Upload**: Upload `.mp4`/`.webm`/`.mov` videos with optional custom thumbnails (or link external MP4 URLs), streamed with HTTP `Range` (`206 Partial Content`) support for smooth seeking.
- **Watch Page**: HTML5 video player, view counter, Like/Dislike toggles, comments (add/delete), and Up Next sidebar.
- **Channels & Subscriptions**: Channel pages, subscribe/unsubscribe, Subscriptions feed, Watch History, and Liked Videos.
- **Authentication**: Register/Sign In with BCrypt password hashing and JWT bearer tokens. Seeded demo account: `demo` / `password123`.

## Quick Start with Oracle Database

### 1. Start Oracle Database Free (via Docker)
```bash
docker compose up -d
```
Wait until Oracle reports healthy (`docker ps`). Default connection:
- **JDBC URL**: `jdbc:oracle:thin:@localhost:1521/FREEPDB1`
- **Username**: `ytclone`
- **Password**: `ytclone_password`

*(Or point to your existing Oracle instance using `ORACLE_URL`, `ORACLE_USER`, `ORACLE_PASSWORD` environment variables, or by editing `src/main/resources/application.properties`.)*

### 2. Run the Spring Boot Application
```bash
mvn spring-boot:run
```
Open **http://localhost:8080** in your browser.

### Optional: Run Without Oracle (Dev Profile)
To test quickly using in-memory H2 in Oracle compatibility mode:
```bash
mvn spring-boot:run "-Dspring-boot.run.profiles=dev"
```

## Key API Endpoints
- `POST /api/auth/register`, `POST /api/auth/login`, `GET /api/auth/me`
- `GET /api/videos`, `POST /api/videos` (multipart), `GET /api/videos/{id}`, `DELETE /api/videos/{id}`
- `GET /api/videos/{id}/stream` (HTTP Range), `GET /api/videos/{id}/thumbnail`
- `POST /api/videos/{id}/react`, `GET/POST /api/videos/{id}/comments`, `DELETE /api/comments/{id}`
- `GET /api/channels/{id}`, `POST /api/channels/{id}/subscribe`
- `GET /api/subscriptions`, `GET /api/subscriptions/feed`, `GET /api/history`, `GET /api/liked`
