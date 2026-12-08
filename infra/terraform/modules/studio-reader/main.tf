terraform {
  required_providers {
    google = {
      source  = "hashicorp/google"
      version = "~> 6.0"
    }
  }
}

# The read-only identity of the studio's alert workflow (ouracademy/srtomy-studio#8): a scheduled
# GitHub Action in srtomy-studio asks Error Reporting how many errors a service has, and opens an issue
# written from numbers and links. It can read errors and metrics and nothing else: no logs, no
# database, no write of any kind. It authenticates by Workload Identity Federation, with no key.
resource "google_project_service" "required" {
  for_each = toset(["clouderrorreporting.googleapis.com", "monitoring.googleapis.com", "iam.googleapis.com", "iamcredentials.googleapis.com", "sts.googleapis.com"])

  project            = var.project_id
  service            = each.value
  disable_on_destroy = false
}

# A second provider in the pool the deploy workflows already use (modules/cicd), as the agent does.
resource "google_iam_workload_identity_pool_provider" "studio" {
  project                            = var.project_id
  workload_identity_pool_id          = var.workload_identity_pool_id
  workload_identity_pool_provider_id = "studio-alerts"
  display_name                       = "Studio alert workflow"

  attribute_mapping = {
    "google.subject"       = "assertion.sub"
    "attribute.repository" = "assertion.repository"
    "attribute.ref"        = "assertion.ref"
  }

  # Only this repo and only its default branch: a pull request (or a fork) cannot mint a token.
  attribute_condition = "assertion.repository == \"${var.github_repo}\" && assertion.ref == \"refs/heads/${var.branch}\""

  oidc {
    issuer_uri = "https://token.actions.githubusercontent.com"
  }

  depends_on = [google_project_service.required]
}

resource "google_service_account" "reader" {
  project      = var.project_id
  account_id   = "studio-alert-reader"
  display_name = "Studio alert reader (read-only)"
  description  = "Impersonated by the srtomy-studio alert workflow through Workload Identity Federation. Reads Error Reporting and metrics; nothing else."

  depends_on = [google_project_service.required]
}

resource "google_service_account_iam_member" "wif_impersonation" {
  service_account_id = google_service_account.reader.name
  role               = "roles/iam.workloadIdentityUser"
  member             = "principalSet://iam.googleapis.com/${var.workload_identity_pool_name}/attribute.repository/${var.github_repo}"
}

resource "google_project_iam_member" "reader" {
  for_each = toset(["roles/errorreporting.viewer", "roles/monitoring.viewer"])

  project = var.project_id
  role    = each.value
  member  = "serviceAccount:${google_service_account.reader.email}"
}
