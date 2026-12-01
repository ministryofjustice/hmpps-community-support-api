#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "$0")/../../.." && pwd)"
work=$(mktemp -d "${TMPDIR:-/tmp}/offence-wiremock-test.XXXXXX")
trap 'rm -rf -- "$work"' EXIT
mkdir -p "$work/bin" "$work/scripts" "$work/wiremock_mappings"
cp "$root/bin/local-data" "$work/bin/"
cp -R "$root/scripts/local-data" "$work/scripts/"
cd "$work"

fail() { printf 'FAIL: %s\n' "$*" >&2; exit 1; }
generate() { "$work/bin/local-data" seed offences "$@"; }
cleanup() { "$work/bin/local-data" clean offences "$@"; }
mapping() { printf '%s/wiremock_mappings/offence-and-sentence-%s.json' "$work" "$1"; }
expect_failure() {
  if "$@" > "$work/output" 2>&1; then fail "Expected failure: $*"; fi
}

# Verify exact response fields and values for zero, one and multiple entries.
for count in 0 1 3; do
  {
    if [[ -f $(mapping X123456) ]]; then printf 'y\n'; fi
    printf '%s\n' "$count"
    for ((i = 0; i < count; i++)); do printf 'y\n'; done
  } | generate X123456 > "$work/output"
  jq -e --argjson count "$count" '
    .priority == 1 and
    .request == {method: "GET", urlPath: "/case/X123456/offence-and-sentence"} and
    .response.status == 200 and
    .response.headers == {"Content-Type": "application/json"} and
    (.response.jsonBody | length == $count) and
    (.response.jsonBody | to_entries | all(
      (.key + 1) as $id | .value |
      keys == ["eventId", "offence", "offenceSubCategory", "outcome", "sentenceEndDate"] and
      .eventId == $id and
      .sentenceEndDate == "2030-12-31T00:00:00Z" and
      ([.offence, .offenceSubCategory, .outcome] |
        all(keys == ["code", "description"] and all(.[]; type == "string" and length > 0)))
    ))
  ' "$(mapping X123456)" > /dev/null || fail "Invalid response for count $count"
done

# Default overwrite cancellation leaves the file unchanged.
cp "$(mapping X123456)" "$work/original"
printf '\n' | generate X123456 > "$work/output"
cmp "$(mapping X123456)" "$work/original" || fail "Cancelled overwrite changed mapping"

# Invalid count/confirmation answers reprompt; leading zeros are decimal.
printf 'y\n-1\nabc\n1.5\n9999999999999999\n00008\nmaybe\nn\ny\nn\nn\nn\nn\nn\nn\n' |
  generate X123456 > "$work/output"
jq -e '
  (.response.jsonBody | length == 8) and
  .response.jsonBody[0].sentenceEndDate == null and
  .response.jsonBody[1].sentenceEndDate == "2030-12-31T00:00:00Z"
' "$(mapping X123456)" > /dev/null || fail "Invalid input handling or end dates"
grep -q 'Please enter y or n.' "$work/output" || fail "Missing confirmation validation"

# EOF must fail without creating or replacing a mapping, even after some answers.
expect_failure generate X999999 < /dev/null
[[ ! -e $(mapping X999999) ]] || fail "EOF created a mapping"
cp "$(mapping X123456)" "$work/original"
printf 'y\n2\ny\n' | expect_failure generate X123456
cmp "$(mapping X123456)" "$work/original" || fail "EOF changed existing mapping"

expect_failure generate < /dev/null
expect_failure generate x123456 < /dev/null
expect_failure generate X12345 < /dev/null
expect_failure cleanup < /dev/null
expect_failure cleanup --all X123456 < /dev/null
expect_failure cleanup --only < /dev/null
expect_failure cleanup --except < /dev/null
expect_failure cleanup --only X123456,invalid < /dev/null
expect_failure cleanup --only X123456, < /dev/null
expect_failure cleanup --only ,X123456 < /dev/null
expect_failure cleanup --only X123456,,X654321 < /dev/null
expect_failure "$work/bin/local-data" unknown offences < /dev/null
expect_failure "$work/bin/local-data" seed unknown < /dev/null
expect_failure "$work/bin/local-data" seed < /dev/null
cmp "$(mapping X123456)" "$work/original" || fail "Invalid arguments changed mapping"

for crn in X654321 Z111111; do printf '0\n' | generate "$crn" > "$work/output"; done
printf '{"mappings":[]}\n' > wiremock_mappings/ndeliusMock.json
printf '{}\n' > wiremock_mappings/offence-and-sentence-invalid.json
ln -s ndeliusMock.json "$(mapping X999999)"
expect_failure generate X999999 < /dev/null
grep -q 'symbolic link' "$work/output" || fail "Missing symbolic link error"

printf '\n' | cleanup --all > "$work/output"
[[ -f $(mapping X123456) && -f $(mapping X654321) && -f $(mapping Z111111) ]] ||
  fail "Cleanup did not default to cancellation"
expect_failure cleanup --all < /dev/null
[[ -f $(mapping X123456) ]] || fail "Interrupted cleanup deleted mapping"

printf 'y\n' | cleanup --except X123456,X654321 > "$work/output"
[[ -f $(mapping X123456) && -f $(mapping X654321) && ! -e $(mapping Z111111) ]] ||
  fail "Cleanup except selected wrong CRNs"
grep -q 'Mappings to delete:' "$work/output" || fail "Missing deletion preview"
printf '0\n' | generate Z111111 > "$work/output"
printf 'y\n' | cleanup --only X123456,X654321 > "$work/output"
[[ ! -e $(mapping X123456) && ! -e $(mapping X654321) && -f $(mapping Z111111) ]] ||
  fail "Cleanup only selected wrong CRNs"
printf 'y\n' | cleanup --all > "$work/output"
[[ ! -e $(mapping Z111111) ]] || fail "Cleanup all left generated mapping"
[[ -L $(mapping X999999) && -f wiremock_mappings/offence-and-sentence-invalid.json ]] ||
  fail "Cleanup removed unrelated mapping or symbolic link"
[[ $(< wiremock_mappings/ndeliusMock.json) == '{"mappings":[]}' ]] ||
  fail "Cleanup changed unrelated file"
cleanup --all < /dev/null > "$work/output"
grep -q 'No matching' "$work/output" || fail "Empty cleanup should not prompt"

# Commands resolve paths independently of the caller's working directory.
cd wiremock_mappings
printf '0\n' | generate X123456 > "$work/output"
[[ -f $(mapping X123456) ]] || fail "Generation from another directory failed"
printf 'y\n' | cleanup --only X123456 > "$work/output"
[[ ! -e $(mapping X123456) ]] || fail "Cleanup from another directory failed"

"$work/bin/local-data" --help > "$work/output"
grep -q 'seed offences' "$work/output" || fail "Missing command help"
"$work/bin/local-data" seed offences --help > "$work/output"
printf 'invalid\n1\nX123456\n0\n' | "$work/bin/local-data" > "$work/output"
[[ -f $(mapping X123456) ]] || fail "Interactive menu failed to seed mapping"
printf 'invalid\n2\ninvalid\n3\nX123456\ny\n' | "$work/bin/local-data" > "$work/output"
[[ ! -e $(mapping X123456) ]] || fail "Interactive menu failed to clean mapping"
printf '3\n' | "$work/bin/local-data" > "$work/output"
expect_failure "$work/bin/local-data" < /dev/null
printf 'X123456\n0\n' | generate > "$work/output"
[[ -f $(mapping X123456) ]] || fail "Seed command did not prompt for CRN"
printf '2\nX123456\ny\n' | cleanup > "$work/output"
[[ -f $(mapping X123456) ]] || fail "Interactive except removed preserved CRN"
printf '1\ny\n' | cleanup > "$work/output"
[[ ! -e $(mapping X123456) ]] || fail "Interactive all did not clean mapping"

echo "All local-data offence/sentence checks passed."
