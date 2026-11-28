output "app_url" {
  description = "Open this in a browser (give it about 10 to 15 minutes after apply)"
  value       = "http://${aws_eip.primehaven.public_ip}"
}

output "eureka_url" {
  value = "http://${aws_eip.primehaven.public_ip}:9000"
}

output "check_setup_progress" {
  value = "ssh ubuntu@${aws_eip.primehaven.public_ip} 'tail -f /var/log/primehaven-setup.log'  (needs key_name set)"
}
