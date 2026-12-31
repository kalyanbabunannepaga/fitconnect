#!/bin/bash
# Stress-tests the app that run.sh started on this computer. Output is also saved to load-log.txt.
# "bash load-test.sh users" finds how many people can use it at once (saved to load-log-users.txt).
cd "$(dirname "$0")" || exit 1
# Read from .env and passed by name, so the values never appear on screen or in the log.
export ADMIN_EMAIL="$(grep '^ADMIN_EMAIL=' .env | cut -d= -f2-)"
export ADMIN_PASSWORD="$(grep '^ADMIN_PASSWORD=' .env | cut -d= -f2-)"
docker run --rm --network fitconnect_default -v "$PWD/loadtest":/t:ro \
  -e ADMIN_EMAIL -e ADMIN_PASSWORD gradle:8.14-jdk21 java /t/LoadTest.java "$@" 2>&1 | tee "load-log${1:+-$1}.txt"
