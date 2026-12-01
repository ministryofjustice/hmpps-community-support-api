#!/usr/bin/env bash

MAPPINGS_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)/wiremock_mappings"

fail() {
  printf 'ERROR: %s\n' "$*" >&2
  exit 1
}

validate_crn() {
  [[ $1 =~ ^[A-Z][0-9]{6}$ ]] || fail "CRNs must be an uppercase letter and six digits, e.g. X123456"
}

read_answer() {
  printf '%s' "$1"
  IFS= read -r answer || fail "Cancelled: input interrupted."
}

confirm() {
  while true; do
    read_answer "$1 [y/N]: "
    case "$answer" in
      [yY]|[yY][eE][sS]) return 0 ;;
      ""|[nN]|[nN][oO]) return 1 ;;
      *) echo "Please enter y or n." ;;
    esac
  done
}

print_reload_instructions() {
  echo "If WireMock is running, reload file mappings with:"
  echo "  curl --fail-with-body -X POST http://localhost:9091/__admin/mappings/reset"
  echo "This also discards mappings added only through the admin API."
}
