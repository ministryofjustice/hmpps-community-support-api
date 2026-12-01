#!/usr/bin/env bash
set -euo pipefail

source "$(dirname "$0")/../common.sh"

[[ $# -le 1 ]] || fail "Usage: ./bin/local-data seed offences [CRN]"
command -v jq >/dev/null 2>&1 || fail "jq is required. Install jq and try again."

if [[ $# == 0 ]]; then
  read_answer "CRN (e.g. X123456): "
  crn=$answer
else
  crn=$1
fi
validate_crn "$crn"
path="$MAPPINGS_DIR/offence-and-sentence-$crn.json"
[[ ! -L "$path" ]] || fail "Refusing to overwrite symbolic link: $path"
[[ ! -e "$path" || -f "$path" ]] || fail "Not a regular file: $path"
if [[ -f "$path" ]] && ! confirm "Replace ${path##*/}?"; then
  echo "Cancelled; no files changed."
  exit 0
fi

while true; do
  read_answer "How many offence/sentence entries? (0, 1, or more): "
  count=$answer
  if [[ $count =~ ^[0-9]+$ ]]; then
    # Strip leading zeros before Bash arithmetic (which otherwise treats them as octal).
    while [[ ${#count} -gt 1 && $count == 0* ]]; do count=${count#0}; done
    if [[ ${#count} -le 15 ]]; then break; fi
  fi
  echo "Please enter a whole number between 0 and 999999999999999."
done

dates='['
separator=''
for ((event_id = 1; event_id <= count; event_id++)); do
  end_date=null
  if confirm "Entry $event_id: include a placeholder sentence end date?"; then
    end_date='"2030-12-31T00:00:00Z"'
  fi
  dates+="$separator$end_date"
  separator=','
done
dates+=']'

mkdir -p "$MAPPINGS_DIR"
temporary_file=$(mktemp "$MAPPINGS_DIR/.offence-and-sentence.XXXXXX")
trap 'rm -f -- "$temporary_file"' EXIT
jq -n --arg crn "$crn" --argjson dates "$dates" \
  -f "$(dirname "$0")/mapping.jq" > "$temporary_file"
mv -f -- "$temporary_file" "$path"
printf 'Wrote %s (%s entries).\n' "$path" "$count"
print_reload_instructions