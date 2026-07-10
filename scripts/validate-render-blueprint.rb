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
abort "Render database topology is invalid" unless database.values_at("plan", "region", "postgresMajorVersion") == ["free", "oregon", "17"]
abort "Render database must reject public IP access" unless database["ipAllowList"] == []

puts "Render Blueprint is valid"
