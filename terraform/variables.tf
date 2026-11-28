variable "region" {
  description = "AWS region"
  type        = string
  default     = "ap-south-1" # Mumbai
}

variable "instance_type" {
  description = "EC2 size. 7 Java services need about 4 GB RAM."
  type        = string
  default     = "t3.medium"
}

variable "repo_url" {
  description = "Public GitHub repo the server clones"
  type        = string
  default     = "https://github.com/krishna-medapati/real-estate-platform.git"
}

variable "repo_branch" {
  type    = string
  default = "main"
}

variable "key_name" {
  description = "Optional EC2 key pair name, only needed if you want SSH access"
  type        = string
  default     = ""
}

variable "admin_cidr" {
  description = "Who can reach SSH (22) and the Eureka dashboard (9000). Use your IP, e.g. 203.0.113.5/32"
  type        = string
  default     = "0.0.0.0/0"
}
