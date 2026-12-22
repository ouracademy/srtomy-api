variable "project_id" {
  type = string
}

variable "workload_identity_pool_id" {
  description = "Id of the GitHub Actions pool (modules/cicd), where this module adds its provider."
  type        = string
}

variable "workload_identity_pool_name" {
  description = "Full resource name of that pool."
  type        = string
}

variable "github_repo" {
  description = "The repository whose workflow may use this identity."
  type        = string
  default     = "ouracademy/srtomy-studio"
}

variable "branch" {
  description = "The only branch whose workflow may use it."
  type        = string
  default     = "main"
}
