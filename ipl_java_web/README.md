# IPL Java Web Conversion

This folder contains a Java + HTML/CSS/JS conversion of your Streamlit IPL project.

## Stack
- Backend: Spring Boot (Java 17)
- Frontend: Vanilla HTML/CSS/JavaScript (served from Spring static resources)
- Data source: `../ipl_analysis_code/matches.csv` and `../ipl_analysis_code/deliveries.csv`
- Auth + Users: MySQL + Spring Data JPA + session-based login

## Run
```bash
cd ipl_java_web
mvn spring-boot:run
```

Open:
- Login / Signup: `http://localhost:8080/`
- Analytics Dashboard (after login): `http://localhost:8080/dashboard.html`

## API Endpoints
- `POST /api/auth/signup`
- `POST /api/auth/login`
- `POST /api/auth/logout`
- `GET /api/auth/me`
- `GET /api/dashboard/summary`
- `GET /api/meta/options`
- `GET /api/matches`
- `GET /api/matches/{matchId}/scorecard`
- `GET /api/players/{playerName}/analysis`
- `GET /api/teams/{teamName}/analysis`
- `GET /api/league/overview`
- `POST /api/predict/win`
- `POST /api/predict/score`

## Database Config
Configured in `src/main/resources/application.yml`:
- `spring.datasource.url=jdbc:mysql://localhost:3306/ipl_app`
- `spring.datasource.username=root`
- `spring.datasource.password=1234`
- `spring.jpa.hibernate.ddl-auto=update`

## Note on ML Models
Original Python project used `.pkl` scikit-learn pipelines. Java cannot directly execute those pickle models, so this converted backend uses data-driven heuristic predictors with IPL historical context.
