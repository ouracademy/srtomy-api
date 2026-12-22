variable "project_id" {
  type = string
}

variable "alert_emails" {
  description = "Addresses that receive every alert of this module (the owner's)."
  type        = list(string)

  validation {
    condition     = length(var.alert_emails) > 0
    error_message = "At least one address: an alert nobody receives is not an alert."
  }
}

variable "error_threshold" {
  description = "How many ERROR entries in the window raise the alert."
  type        = number
  default     = 5
}

variable "error_window_seconds" {
  description = "The window, in seconds, over which ERROR entries are counted."
  type        = number
  default     = 300
}

variable "billing_account_id" {
  description = "Billing account of the project, like 012345-6789AB-CDEF01. Empty: no budget is created."
  type        = string
  default     = ""
}

variable "budget_usd" {
  description = "Monthly budget of this project in USD. The owner's cap is $100 for everything (the Claude plan included); what is left for GCP is the owner's call."
  type        = number
  default     = 30
}

variable "budget_thresholds" {
  description = "Fractions of the budget that send an email (0.5 is 50 %)."
  type        = list(number)
  default     = [0.5, 0.8, 1.0]
}
