#!/usr/bin/env ruby

require "yaml"

blueprint = YAML.safe_load(File.read(File.expand_path("../render.yaml", __dir__)))
services = blueprint.fetch("services")
databases = blueprint.fetch("databases")
abort "Render Blueprint must define exactly one service" unless services.size == 1
abort "Render Blueprint must define exactly one database" unless databases.size == 1

service = services.fetch(0)
database = databases.fetch(0)
abort "Render web service topology is invalid" unless service.values_at("type", "runtime", "plan", "region") == ["web", "docker", "free", "oregon"]
abort "Render health check is invalid" unless service["healthCheckPath"] == "/actuator/health/readiness"
abort "Render deploys must wait for checks" unless service["autoDeployTrigger"] == "checksPass"
abort "Free Render services cannot set a shutdown delay" if service.key?("maxShutdownDelaySeconds")
environment = service.fetch("envVars").to_h { |entry| [entry.fetch("key"), entry] }
manual_secrets =
  %w[
    FREIGHTPAY_WEBHOOK_MASTER_KEY
    FREIGHTPAY_JWT_PRIVATE_KEY
    FREIGHTPAY_JWT_PUBLIC_KEY
    FREIGHTPAY_BOOTSTRAP_PASSWORD
  ]
unless manual_secrets.all? { |key| environment.fetch(key)["sync"] == false }
  abort "Format-sensitive Render secrets must be supplied manually"
end
abort "Render database topology is invalid" unless database.values_at("plan", "region", "postgresMajorVersion") == ["free", "oregon", "17"]
abort "Render database must reject public IP access" unless database["ipAllowList"] == []

puts "Render Blueprint is valid"
