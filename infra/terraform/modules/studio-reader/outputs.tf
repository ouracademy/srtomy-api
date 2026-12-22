output "workload_identity_provider" {
  description = "Full resource name to pass as workload_identity_provider to google-github-actions/auth in the studio."
  value       = google_iam_workload_identity_pool_provider.studio.name
}

output "service_account_email" {
  description = "Email to pass as service_account to google-github-actions/auth in the studio."
  value       = google_service_account.reader.email
}
