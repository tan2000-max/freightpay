.PHONY: up down backend-test frontend-check verify

up:
	docker compose up --build

down:
	docker compose down

backend-test:
	cd backend && ./mvnw verify

frontend-check:
	cd frontend && npm run check

verify: backend-test frontend-check
