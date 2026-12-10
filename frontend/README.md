# CAR-HMS frontend

The Angular app uses the CAR-HMS API for accounts, hikes, registrations and administration.

Run the full application from the repository root with `docker compose up --build`, then open http://localhost:4200.

For local development, start the backend on port 8080 and run:

```sh
npm ci
npm start
```

The development proxy forwards requests to the backend. Use `npm run build` to build the frontend and `npm test -- --watch=false` to run its tests. See the [API guide](../docs/api.md) for the request and response formats.
