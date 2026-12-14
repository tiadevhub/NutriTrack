# NutriTrack deployment

## Docker smoke test (recommended before cloud hosting)

From this directory:

```sh
docker build -t nutritrack .
docker run --rm -p 8080:8080 -v nutritrack-data:/app/data nutritrack
```

Open `http://localhost:8080`. The named Docker volume keeps the H2 database outside the container so rebuilding/replacing the container does not erase it.

## Render deployment

1. Push this repository to GitHub.
2. In Render, create **New → Web Service**, connect `tiadevhub/NutriTrack`, and select the `deployment-prep` branch for testing.
3. Choose **Docker** as the runtime.
4. Set **Root Directory** to `FoodNutritionCalculator_NutriTrack_Eval2`.
5. Set the health check path to `/`.
6. For persistent H2 data, attach a persistent disk mounted at `/app/data`. The app stores its database under `./data`; without persistent storage, data on an ephemeral host can be lost during restarts or redeploys.
7. Deploy, then verify the home page, add a test meal, restart/redeploy, and confirm the test data remains.

A persistent disk may incur hosting charges. Do not enable paid resources without reviewing the provider's current pricing. A free ephemeral instance can be used for a temporary demo, but it is not suitable for promising durable saved data.

## Important

- Do not commit `data/`, database files, credentials, or real user data.
- The app is currently single-user and has no login/authentication. Do not collect sensitive personal information on a public deployment.
- This deployment configuration is a preparation step; a successful Docker build and live deployment still need to be verified in the target hosting account.
