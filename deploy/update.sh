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

	# For the log of the Deploy action, so the state can be seen on GitHub as well: the machine and the
	# voice-worker. Its log holds numbers and session ids only. Never fails the deployment
	{
		echo "--- server"
		df -h / | tail -n 1
		free -h
		echo "--- voice-worker"
		docker compose -f docker-compose.prod.yml --env-file deploy/.env ps voice-worker
		docker compose -f docker-compose.prod.yml --env-file deploy/.env logs --no-color --tail 40 voice-worker
	} || true

	exit
}
