terraform {
  required_providers {
    google = {
      source  = "hashicorp/google"
      version = "~> 6.0"
    }
  }
}

locals {
  required_apis = [
    "logging.googleapis.com",
    "monitoring.googleapis.com",
  ]
}

resource "google_project_service" "required" {
  for_each = toset(local.required_apis)

  project            = var.project_id
  service            = each.value
  disable_on_destroy = false
}

# The owner hears first: every alert of this module goes to these addresses, with no agent in the
# loop (ouracademy/srtomy-studio#8). The text of an alert is never read by an agent; the studio
# reads GCP through its own read-only account (modules/studio-reader) and writes a fixed template.
resource "google_monitoring_notification_channel" "email" {
  for_each = toset(var.alert_emails)

  project      = var.project_id
  display_name = "Alerts to ${each.value}"
  type         = "email"
  labels = {
    email_address = each.value
  }

  depends_on = [google_project_service.required]
}

# Counts the ERROR (or worse) log entries of the Cloud Run services. Error Reporting groups the same
# entries, but its own "new error" notifications can only be switched on in the console: there is no
# Terraform resource for them, so this metric is the declared, reviewable equivalent.
resource "google_logging_metric" "service_errors" {
  project     = var.project_id
  name        = "service-errors"
  description = "ERROR and worse log entries of the Cloud Run services of ${var.project_id}."
  filter      = "resource.type=\"cloud_run_revision\" AND severity>=ERROR"

  metric_descriptor {
    metric_kind = "DELTA"
    value_type  = "INT64"
    unit        = "1"
  }

  depends_on = [google_project_service.required]
}

resource "google_monitoring_alert_policy" "service_errors" {
  project      = var.project_id
  display_name = "Errors in the Cloud Run services (${var.project_id})"
  combiner     = "OR"
  enabled      = true

  conditions {
    display_name = "At least ${var.error_threshold} ERROR entries in ${var.error_window_seconds / 60} minutes"

    condition_threshold {
      filter          = "metric.type=\"logging.googleapis.com/user/${google_logging_metric.service_errors.name}\" AND resource.type=\"cloud_run_revision\""
      comparison      = "COMPARISON_GT"
      threshold_value = var.error_threshold - 1
      duration        = "0s"

      aggregations {
        alignment_period     = "${var.error_window_seconds}s"
        per_series_aligner   = "ALIGN_SUM"
        cross_series_reducer = "REDUCE_SUM"
        group_by_fields      = ["resource.label.service_name"]
      }

      trigger {
        count = 1
      }
    }
  }

  # One email an hour at most per incident: an error loop must not fill the owner's inbox.
  alert_strategy {
    notification_rate_limit {
      period = "3600s"
    }
    auto_close = "86400s"
  }

  notification_channels = [for channel in google_monitoring_notification_channel.email : channel.name]

  documentation {
    mime_type = "text/markdown"
    content   = "ERROR entries in a Cloud Run service of ${var.project_id}. Open Error Reporting in the console to see the grouped errors."
  }
}

# The GCP budget. It needs the billing account, which is not a secret but is not in the repo: pass it
# as TF_VAR_billing_account_id. Without it no budget is created, so a plan still works.
resource "google_billing_budget" "monthly" {
  count = var.billing_account_id == "" ? 0 : 1

  billing_account = var.billing_account_id
  display_name    = "GCP monthly budget (${var.project_id})"

  budget_filter {
    projects = ["projects/${data.google_project.this.number}"]
  }

  amount {
    specified_amount {
      currency_code = "USD"
      units         = tostring(var.budget_usd)
    }
  }

  dynamic "threshold_rules" {
    for_each = var.budget_thresholds
    content {
      threshold_percent = threshold_rules.value
    }
  }

  all_updates_rule {
    monitoring_notification_channels = [for channel in google_monitoring_notification_channel.email : channel.id]
    disable_default_iam_recipients   = true
  }
}

data "google_project" "this" {
  project_id = var.project_id
}
