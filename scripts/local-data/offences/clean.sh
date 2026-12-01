#!/usr/bin/env bash
set -euo pipefail

source "$(dirname "$0")/../common.sh"

usage="Usage: ./bin/local-data clean offences [--all | --except CRN,CRN | --only CRN,CRN]"
if [[ $# == 0 ]]; then
  echo "  1) Remove all generated offence/sentence mappings"
  echo "  2) Keep listed CRNs; remove all others"
  echo "  3) Remove only listed CRNs"
  while true; do
    read_answer "Choose cleanup scope [1-3]: "
    case "$answer" in
      1) set -- --all; break ;;
      2|3)
        if [[ $answer == 2 ]]; then mode=--except; else mode=--only; fi
        read_answer "CRNs (comma-separated, without spaces): "
        set -- "$mode" "$answer"
        break
        ;;
      *) echo "Please enter 1, 2 or 3." ;;
    esac
  done
fi
mode=$1
case "$mode" in
  --all) [[ $# == 1 ]] || fail "$usage" ;;
  --except|--only)
    [[ $# == 2 ]] || fail "$usage"
    [[ $2 != ,* && $2 != *, && $2 != *,,* && -n $2 ]] || fail "Empty CRN in list"
    IFS=',' read -r -a crns <<< "$2"
    for crn in "${crns[@]}"; do validate_crn "$crn"; done
    ;;
  *) fail "$usage" ;;
esac

paths=()
for path in "$MAPPINGS_DIR"/offence-and-sentence-*.json; do
  [[ -f "$path" && ! -L "$path" ]] || continue
  filename=${path##*/}
  [[ $filename =~ ^offence-and-sentence-([A-Z][0-9]{6})\.json$ ]] || continue
  crn=${BASH_REMATCH[1]}
  selected=false
  if [[ $mode != --all && ,$2, == *",$crn,"* ]]; then selected=true; fi
  if [[ $mode == --all || ($mode == --only && $selected == true) || ($mode == --except && $selected == false) ]]; then
    paths+=("$path")
  fi
done

if [[ ${#paths[@]} == 0 ]]; then
  echo "No matching generated offence/sentence mappings found."
  exit 0
fi
echo "Mappings to delete:"
printf '  %s\n' "${paths[@]##*/}"
if ! confirm "Delete these ${#paths[@]} mapping(s)?"; then
  echo "Cancelled; no files changed."
  exit 0
fi
rm -- "${paths[@]}"
printf 'Deleted %s mapping(s).\n' "${#paths[@]}"
print_reload_instructions
