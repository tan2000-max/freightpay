.PHONY: backend-test frontend-check verify

backend-test:
	cd backend && ./mvnw test

frontend-check:
	cd frontend && npm run check

verify: backend-test frontend-check
