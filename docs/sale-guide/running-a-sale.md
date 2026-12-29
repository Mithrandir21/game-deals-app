# Running a sale with the sale guide

From the reusable guide release on, the app's sale guide (the Home card, the hub, the lists and the one reminder) follows one server file: `store/site/sale.json`. The companion server serves it at `https://gamedeals.bam.pm/events/sale.json` with `Cache-Control: no-store`. A new sale is a change to this file and a Worker deploy, not an app release.

Plan and decisions: Steam's seasonal sales only, with Steam always the lead store; one sale at a time (overlapping sales are one season); one reminder per sale.

## The file

```json
{
  "schemaVersion": 2,
  "eventId": "steam-spring-2027",
  "enabled": false,
  "visibleFrom": "2027-03-11T00:00:00Z",
  "saleStart": "2027-03-18T17:00:00Z",
  "end": "2027-03-25T17:00:00Z",
  "name": "Spring Sale",
  "look": "spring",
  "copy": {
    "title": "Spring Sale guide",
    "beforeSale": "The Spring Sale starts soon. Explore games already discounted across stores.",
    "duringSale": "Find discounted games from your waitlist, followed series, and popular picks."
  }
}
```

| Field | Rule |
|---|---|
| `eventId` | Lowercase words joined by hyphens. **A new id for every sale**: the reminder is kept per id, so reusing one means no reminder. Only the test file's id ends in `-test`. |
| `enabled` | The off switch. Off hides the guide at once on any phone that checks. |
| `visibleFrom`, `saleStart`, `end` | UTC, to the whole second, in that order. Steam: 10:00 Pacific, so 18:00 UTC in winter and 17:00 UTC from mid-March to early November. |
| `name` | Read after "The": "The Spring Sale is on", "The Spring Sale starts soon". 1–40 characters, not starting with "The". Also the list page's strip and the reminder's title. |
| `look` | `winter`, `spring` or `neutral`. An app that doesn't know a look (an older version meeting a newer one) shows neutral. A new look needs an app release first; add it to `KNOWN_LOOKS` in `validate_event.py` in that release. |
| `copy.title` | The guide's top bar ("Spring Sale guide"). `beforeSale` and `duringSale` are the guide's intro lines. |

Times are typed by hand and everyone sees them. Check each against Valve's page before switching the file on.

## Steps for each sale

1. About two weeks before: edit `store/site/sale.json` with the new id, name, look, dates and wording, `enabled: false`. Run:

   ```bash
   python3 store/site/validate_event.py
   python3 -m unittest discover -s store/site -p 'test_*.py'
   node --test store/site/test_*.mjs
   ```

2. Rehearse on a debug build with the test file (below) if anything about the sale is new.
3. On the switch-on day (about a week before the sale starts): set `enabled: true`, validate, deploy, then check:

   ```bash
   curl -sSi https://gamedeals.bam.pm/events/sale.json | grep -iE '^(HTTP|cache-control|date)|"enabled"|"eventId"'
   ```

   Phones pick it up the next time Home opens or within 15 minutes, and show the card from `visibleFrom`.
4. Sale week: check Sentry once a day for IsThereAnyDeal refusals. If refusals reach more than about 5 different users within an hour, switch the file off.
5. After `end`: the guide hides itself. Then set `enabled: false` and deploy, so a later clock or cache problem can't bring it back.

Deploys go through the Cloudflare connector, as in `docs/winter-sale/rollout-runbook.md`. The upload must include **every** module, now including `sale.json` and `sale-test.json` (each as `export default {…};` with type `application/javascript+module`). Use `keep_bindings: ["secret_text"]` and the D1, KV and rate-limit bindings from `store/site/README.md`, with observability off.

## The 2026 winter file and older app versions

Apps before the reusable guide read only `/events/winter-sale-2026.json`. The Worker keeps serving it. After the Winter Sale ends (4 Jan 2027, 18:00 UTC), switch it off and leave it off; those versions then show no guide, and there is no update prompt for them (Bam's call).

**Until 4 Jan 2027, 18:00 UTC, don't deploy this Worker from the repository as it is.** Since 29 Dec 2026 (v1.9.0) the live server differs from it on purpose, so every app version keeps the Winter Sale guide:

- `winter-sale-2026.json` is live with `enabled: true`; the repository copy says `false`.
- `sale.json` is live with the Winter Sale: the same id (`steam-winter-2026`, so nobody gets a second reminder), dates and wording, `name` "Winter Sale", `look` `winter`, `enabled: true`. The repository copy already holds the Spring Sale, switched off.
- `device-ratings.mjs` is live without the Mac version of Steam games. Deploy the repository's copy before switching `platform_labels` on.

After the sale ends, deploy the repository's copies: that switches the winter file off and puts the Spring Sale in place, still off.

## Testing with the test file

`store/site/sale-test.json` (served at `/events/sale-test.json`) works like the winter test file:

1. Install a debug build and turn on Account → Developer tools → Sale guide → Use the test event file. Reopen the app.
2. Put test dates (and the look being tested) in `sale-test.json`, set `enabled: true`, and deploy. Its id must end in `-test`, so its reminder never uses up a real sale's.
3. Test the card, hub, lists, reminder and its tap. Keep IsThereAnyDeal use low: a few hub opens and a few pages, not long scrolling, and not during a big sale.
4. Switch the test file off again, and turn the developer switch off.
