output "notification_channel_ids" {
  description = "The email channels, for any other alert that should reach the owner."
  value       = [for channel in google_monitoring_notification_channel.email : channel.id]
}
