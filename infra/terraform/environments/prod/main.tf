terraform {
  required_providers {
    google = {
      source  = "hashicorp/google"
      version = "~> 6.0"
    }
    neon = {
      source  = "kislerdm/neon"
      version = "~> 0.14"
    }
  }

  backend "gcs" {
    bucket = "sr-tommy-terraform-state"
    prefix = "terraform/state/prod"
  }
}

provider "google" {
  project = "sr-tommy-prod"
  region  = "southamerica-west1"
}

# Reads the API key from the NEON_API_KEY environment variable — never commit
# it. Generate one from the organization's settings, not a personal account's
# (an org-scoped project needs an org-scoped key).
provider "neon" {}

# Export it as TF_VAR_resend_api_key (never commit it).
variable "resend_api_key" {
  type      = string
  sensitive = true
}

# Kapso, the WhatsApp provider (issues ouracademy/srtomy-api#128 to #130). Export each as TF_VAR_<name> (never commit them).
variable "kapso_api_key" {
  type      = string
  sensitive = true
}

variable "kapso_webhook_secret" {
  type      = string
  sensitive = true
}

# The WhatsApp agent (repo srtomy-agent).
variable "agent_kapso_webhook_secret" {
  type      = string
  sensitive = true
}

variable "agent_anthropic_api_key" {
  type      = string
  sensitive = true
  # The agent uses Claude on Vertex AI; only needed to call Anthropic directly.
  default = "not-set"
}

variable "agent_langsmith_api_key" {
  type      = string
  sensitive = true
  default   = "not-set"
}

module "cicd" {
  source = "../../modules/cicd"

  project_id = "sr-tommy-prod"
}

module "neon" {
  source = "../../modules/neon"

  project_name = "sr-tommy-prod"
  org_id       = "org-blue-night-91089070"
}

module "db_secrets" {
  source = "../../modules/db-secrets"

  project_id           = "sr-tommy-prod"
  jdbc_url             = module.neon.jdbc_url
  database_user        = module.neon.database_user
  database_password    = module.neon.database_password
  resend_api_key       = var.resend_api_key
  kapso_api_key        = var.kapso_api_key
  kapso_webhook_secret = var.kapso_webhook_secret
  existing_secret_ids  = ["auth0-client-id", "auth0-client-secret"]
}

# Cloud Scheduler calls the API's internal endpoints (the outbox that sends emails). The account's
# email is set as INTERNAL_SCHEDULER_EMAIL in the deploy workflow.
module "scheduler" {
  source = "../../modules/scheduler"

  project_id = "sr-tommy-prod"
}

# Cloud Tasks queues for the outbox (emails today): one task per message calls the API back.
module "tasks" {
  source = "../../modules/tasks"

  project_id                = "sr-tommy-prod"
  caller_service_account_id = module.scheduler.scheduler_service_account_id
}

# The WhatsApp agent's identity and secrets. Its account is set as INTERNAL_AGENT_EMAIL in the
# API's deploy workflow.
module "agent" {
  source = "../../modules/agent"

  project_id           = "sr-tommy-prod"
  kapso_webhook_secret = var.agent_kapso_webhook_secret
  anthropic_api_key    = var.agent_anthropic_api_key
  langsmith_api_key    = var.agent_langsmith_api_key
  database_url         = module.neon.agent_database_url

  workload_identity_pool_id   = module.cicd.workload_identity_pool_id
  workload_identity_pool_name = module.cicd.workload_identity_pool_name

  depends_on = [module.db_secrets]
}

# Alerts for the owner and the read-only identity of the studio's alert workflow
# (ouracademy/srtomy-studio#8). Export TF_VAR_alert_emails as a JSON list (it is the owner's address:
# never commit it) and, to create the GCP budget, TF_VAR_billing_account_id.
variable "alert_emails" {
  type = list(string)
}

variable "billing_account_id" {
  type    = string
  default = ""
}

module "alerts" {
  source = "../../modules/alerts"

  project_id         = "sr-tommy-prod"
  alert_emails       = var.alert_emails
  billing_account_id = var.billing_account_id
}

module "studio_reader" {
  source = "../../modules/studio-reader"

  project_id                  = "sr-tommy-prod"
  workload_identity_pool_id   = module.cicd.workload_identity_pool_id
  workload_identity_pool_name = module.cicd.workload_identity_pool_name
}

output "agent_auth0_domain" {
  value = module.agent.auth0_domain
}

output "agent_auth0_audience" {
  value = module.agent.auth0_audience
}

output "agent_cors_origins" {
  value = module.agent.cors_origins
}

output "workload_identity_provider" {
  value = module.cicd.workload_identity_provider
}

output "deploy_service_account_email" {
  value = module.cicd.deploy_service_account_email
}

output "artifact_registry_repository_url" {
  value = module.cicd.artifact_registry_repository_url
}

output "neon_database_host" {
  value = module.neon.database_host
}

output "scheduler_service_account_email" {
  value = module.scheduler.scheduler_service_account_email
}

output "api_url" {
  value = module.tasks.api_url
}

output "agent_deploy_workload_identity_provider" {
  value = module.agent.deploy_workload_identity_provider
}

output "agent_deploy_service_account_email" {
  value = module.agent.deploy_service_account_email
}

output "agent_service_account_email" {
  value = module.agent.agent_service_account_email
}

output "studio_workload_identity_provider" {
  value = module.studio_reader.workload_identity_provider
}

output "studio_alert_reader_service_account_email" {
  value = module.studio_reader.service_account_email
}
