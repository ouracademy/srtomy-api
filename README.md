# Sr. Tommy API

The API of Sr. Tommy, a system for churches: Spring Boot on Cloud Run, Postgres, Auth0.

## Setup

- Install [sdkman](https://sdkman.io/) and the Java of `.java-version`: `sdk list java`, then `sdk install java <version>-amzn` and `sdk use java <version>-amzn`.
- Start Postgres: `docker compose up -d`.
- Authenticate to GCP (see below), then run the app: `./mvnw spring-boot:run -Dspring-boot.run.profiles=local`.
- The git hooks of `.githooks` turn on by themselves the first time you build with `./mvnw` (the `git-hooks` profile of `pom.xml`) or when a Claude Code cloud session starts; by hand: `git config core.hooksPath .githooks`. `.githooks/pre-push` runs the first stage of CI before a push.
- Node 22 or later, if you touch a migration: the migration lint (`tools/migration-lint/`) runs on it; install it with `npm ci` there.
- Before you call a change done: `./mvnw verify`.
- What the API does, read from its story test classes without the database: `python3 scripts/features.py` (`--md` for Markdown).

The rules for working on this repo are in [AGENTS.md](./AGENTS.md).

## Users and access

There is no seeded church in the real environments (the demo church below is only for dev): anyone who signs in creates their own (`POST /v1/organizations`)
and becomes its Owner. Access is checked per request with GCP-style roles inherited down the
church → location → group/ministry tree (`iam` module, #117). Access comes
from **positions** (cargos): each position may carry an access level, and whoever holds it
(through a person linked to their user) gets that level on the node and below
(#119). Every linked person is at least a **Member** (read-only)
of the nodes they belong to, with or without a position (#122). Owner is the only access granted directly. Custom
levels are managed from the "Accesos" endpoints (#118). The API
no longer calls the Auth0 Management API.

To store users' emails, add an Auth0 post-login Action that copies them into the access
token under the API's namespace:

```js
exports.onExecutePostLogin = async (event, api) => {
  api.accessToken.setCustomClaim("https://sr-tommy.com/email", event.user.email);
  api.accessToken.setCustomClaim("https://sr-tommy.com/email_verified", event.user.email_verified);
};
```

## Public endpoints

The endpoints anyone can call without signing in and that write (signing up to an event, cancelling
with the code, marking attendance with the QR, the complaints book) allow `rate-limit.public.per-minute`
calls a minute per IP (30 by default); marking attendance counts apart, with
`rate-limit.public.attendance-per-minute` (300 by default), and an IPv6 address counts as its `/64`.
Bucket4j keeps the count in Postgres (`public_rate_limit`) so it holds with several instances; over
it the answer is 429 with `Retry-After`. It is behind the flag
`release_plans_and_payments` (`PublicRateLimitFilter`).

## Invitations and email

Leaders invite people by email (#120). Emails go through
[Resend](https://resend.com): set `resend.api-key` (`sm@resend-api-key` in prod) and, optionally,
`resend.from`. Without a key (local runs, tests) the email is only written to the log, where you
can copy the link. The links point to `app.url` (env `APP_URL`, default `http://localhost:3000`).

## Demo church

`demo.seed.run=true` makes the app write a demo church with only made-up people, events and attendance
(all of it listed in `DemoChurchData`) and then stop. Running it again changes nothing: what is already
there, even if edited, is left as it is, and what is missing is added. It refuses, writing nothing,
unless `demo.seed.environment` is `local` or `dev`.

```sh
# Local Postgres (docker compose up -d):
./mvnw spring-boot:run -Dspring-boot.run.profiles=local \
  -Dspring-boot.run.arguments="--demo.seed.run=true --demo.seed.environment=local"
```

For dev, use the same command with the `prod` profile (the default) and Application Default Credentials
of the dev service account (see below), `--demo.seed.environment=dev`. Do not run it against dev until
the owner has confirmed on the ticket (#222) that dev holds no real data. Never use prod credentials.

## Google Cloud Platform

### Credentials

Application Default Credentials; if a tool does not find them, point to them with `export GOOGLE_APPLICATION_CREDENTIALS=<path>/application_default_credentials.json`.

<!-- arthur only -->

`gcloud auth application-default login`

<!-- for other devs -->

`gcloud auth application-default login --impersonate-service-account sr-tommy-dev-api@sr-tommy-dev.iam.gserviceaccount.com`

### Deploy to Cloud Run

Deploys are automated via GitHub Actions — see `.github/workflows/deploy-dev.yml`
(auto, on every push to `main` once `ci` passes) and `.github/workflows/deploy-prod.yml`
(manual, `workflow_dispatch`, gated by the `production` GitHub Environment). The GCP
infrastructure these workflows use (Workload Identity Federation, Artifact Registry,
the deploy service account, Secret Manager) is provisioned by Terraform — see
`infra/terraform/README.md` for setup and troubleshooting.

There should be no need to deploy by hand, but if you ever do (e.g. to debug the image
build locally), it matches what the workflow runs:

```sh
export IMAGE="southamerica-west1-docker.pkg.dev/sr-tommy-dev/sr-tommy-api/sr-tommy-api:local"
gcloud auth configure-docker southamerica-west1-docker.pkg.dev
./mvnw spring-boot:build-image \
  -Dspring-boot.build-image.imageName=${IMAGE} \
  -Dspring-boot.build-image.builder=gcr.io/buildpacks/builder
docker push ${IMAGE}
gcloud run deploy sr-tommy-api --image ${IMAGE} --region southamerica-west1 --project sr-tommy-dev
```
