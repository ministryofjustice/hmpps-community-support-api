{
  name: ("Generated offence and sentence for " + $crn),
  priority: 1,
  request: {method: "GET", urlPath: ("/case/" + $crn + "/offence-and-sentence")},
  response: {
    status: 200,
    headers: {"Content-Type": "application/json"},
    jsonBody: ($dates | to_entries | map(
      (.key + 1) as $id |
      ($id | tostring) as $number |
      (if $id < 1000 then ("000" + $number)[-3:] else $number end) as $code |
      {
        eventId: $id,
        offence: {code: ("OFF" + $code), description: ("Placeholder offence " + $number)},
        offenceSubCategory: {
          code: ("SUB" + $code),
          description: ("Placeholder offence subcategory " + $number)
        },
        outcome: {code: ("OUT" + $code), description: ("Placeholder sentence " + $number)},
        sentenceEndDate: .value
      }
    ))
  }
}
