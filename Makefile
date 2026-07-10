.PHONY: up down backend-test frontend-check verify render-build render-smoke render-validate

up:
	docker compose up --build

down:
	docker compose down

backend-test:
	cd backend && ./mvnw verify

frontend-check:
	cd frontend && npm run check

verify: backend-test frontend-check

render-build:
	docker build -f Dockerfile.render -t freightpay-render .

render-smoke:
	./scripts/render-smoke.sh

render-validate:
	./scripts/validate-render-blueprint.rb
	./scripts/scan-tracked-secrets.sh
