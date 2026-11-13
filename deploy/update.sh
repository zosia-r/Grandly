#!/bin/sh
# Update the server to the newest main and rebuild what changed (the backend applies new
# migrations when it starts). Run by hand on the server, or by the Deploy GitHub Action
# after every merge to main (see deploy/README.md).

# In braces, so the whole script is read before git pull can change this file
{
	set -eu
	cd "$(dirname "$0")/.."

	git pull --ff-only
	docker compose -f docker-compose.prod.yml --env-file deploy/.env up -d --build --remove-orphans

	# Images of earlier builds would slowly fill the disk
	docker image prune -f

	exit
}
