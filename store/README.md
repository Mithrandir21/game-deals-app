# Store listing

What the App Store listing says, and the support site it links to. The text here is the source of
truth: edit it in a PR, then push it to App Store Connect.

| Path | What |
|---|---|
| `ios/metadata/en-US/*.txt` | Name, subtitle, description, keywords, promotional text, support and privacy URLs |
| `ios/metadata/*.txt` | Copyright and categories (App Store Connect category ids, e.g. `SHOPPING`) |
| `ios/age_rating.json` | Age rating questionnaire answers, by the API's attribute names |
| `ios/review/notes.txt` | Notes for App Review |
| `ios/review/contact.local.json` | App Review contact and demo account. **Gitignored**: the repo is public. Copy `contact.example.json` |
| `site/` | `https://gamedeals.bam.pm/`, the support URL (Cloudflare Worker `gamedeals-site`) |

Screenshots stay on the orphan `store-assets` branch (`ios/screenshots/6.9/`) so the PNGs never
enter the code history. iOS What's New comes from `whatsnew/whatsnew-en-US`, the same file Play uses.
The privacy policy is `https://bam.pm/privacy_policy.txt`, published from the DuoPoint repo's
`tools/site/`, not from here.

## Pushing the iOS listing

Needs Python 3 with `requests`, `PyJWT` and `cryptography`, and an App Store Connect API key:

```bash
export ASC_KEY_ID=L24665HF8T
export ASC_ISSUER_ID=<App Store Connect › Users and Access › Integrations › Issuer ID>
export ASC_KEY_PATH=/path/to/AuthKey_L24665HF8T.p8   # the .p8 from the password manager

python3 store/ios/push_listing.py --version 1.3.0                          # dry run
python3 store/ios/push_listing.py --version 1.3.0 --apply                  # write the text
python3 store/ios/push_listing.py --version 1.3.0 --apply --screenshots     # and the screenshots
```

`--version` is the App Store version. Its build number is derived the way CI derives it
(`1.3.0` → `10300`), and the script attaches that build once it has processed. Without `--apply`
nothing is written. It fetches nothing for screenshots: run `git fetch origin store-assets` first.

It sets: content rights, categories, name, subtitle, privacy URL, age rating, the version string
and copyright, manual release, the version text (What's New from the second release on), the build,
the App Review information, and with `--screenshots` the 6.9" iPhone screenshots.

It never submits. These stay manual in App Store Connect:

- **App Privacy** (no API for it): Diagnostics › Crash Data, Performance Data and Other Diagnostic
  Data, each for App Functionality, not linked, not tracking. Then **Publish**.
- **Pricing and Availability**: Free; every territory except China mainland, which needs an ICP filing.
- **Business › Digital Services Act**: trader status, once per account, or the EU storefronts stay closed.
- **Add for Review**, then **Submit**.

`python3 -m unittest discover -s store/ios` checks the listing against Apple's length limits.

## Publishing the support site

`site/index.html` is the page; `site/worker.js` serves it, and every other path redirects to it.
After editing the page:

```bash
cd store/site && npx wrangler@4 deploy
```

That needs a `wrangler login` once. The Cloudflare connector in Claude Code can publish it too: upload
`worker.js` as the main module and `index.html` as a `text/plain` part to the Workers script
`gamedeals-site`. Either way it only touches gamedeals.bam.pm, never bam.pm itself, which is a separate
Pages site published from the DuoPoint repo. Cloudflare's email obfuscation is on for the zone, so
the page wraps its body in `<!--email_off-->`.
